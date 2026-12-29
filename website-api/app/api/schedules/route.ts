import { and, desc, eq, inArray, isNull, sql } from "drizzle-orm";
import { getDb, getRuntimeEnv } from "../../../db";
import { assignmentHistory, members, schedules, users } from "../../../db/schema";
import { getChatGPTUser } from "../../chatgpt-auth";
import { scheduledMeetingDate } from "../../meeting-date";
import { ensureAssignmentHistoryStorage } from "../../assignment-history-storage";
import { ensureScheduleSoftDeleteStorage } from "../../schedule-soft-delete-storage";
import { sendPushToAssignedMembers } from "../../push-notifications";
import { assignmentNoticeDetails, assignmentNoticeText } from "../../assignment-notification-content";
import { canAccessAnyTool } from "../../permissions";

type Part={id?:number;title?:string;time?:string;section?:string;hasSecondary?:boolean;assignee?:string;assistant?:string;secondaryAssignee?:string;secondaryAssistant?:string};
async function currentUser(){const auth=await getChatGPTUser();if(!auth)return null;const db=getDb();let [user]=await db.select().from(users).where(eq(users.email,auth.email)).limit(1);const adminEmail=(getRuntimeEnv().ADMIN_EMAIL||"").toLowerCase();if(!user){[user]=await db.insert(users).values({email:auth.email,displayName:auth.displayName,role:auth.email.toLowerCase()===adminEmail?"admin":"viewer"}).returning();}return { ...user, accountId: auth.accountId };}
async function scheduleMemberIds(scheduleId:number){await ensureAssignmentHistoryStorage();const rows=await getDb().select({memberId:assignmentHistory.memberId}).from(assignmentHistory).where(eq(assignmentHistory.scheduleId,scheduleId));return [...new Set(rows.map(row=>row.memberId))];}
export async function assignedMemberDetails(meta:Record<string,string>,parts:Part[],memberRows?:Array<{id:number;name:string}>){
  const rows=memberRows||await getDb().select({id:members.id,name:members.name}).from(members);
  const byName=new Map(rows.map(member=>[member.name.trim().toLocaleLowerCase("tl"),member.id]));
  const details=new Map<number,string[]>();
  function add(name:string|undefined,label:string){
    const id=byName.get((name||"").trim().toLocaleLowerCase("tl"));
    if(!id)return;
    const labels=details.get(id)||[];
    if(!labels.includes(label))labels.push(label);
    details.set(id,labels);
  }
  add(meta.chairman,"Chairman");
  add(meta.openingPrayer,"Panalangin sa simula");
  add(meta.adviser,"Second Hall Adviser");
  for(const part of parts){
    const title=(part.title||"Bahagi sa pulong").replace(/^\\s*\\d+\\.\\s*/,"").trim();
    const isStudy=/pag-aaral ng kongregasyon sa bibliya/i.test(title);
    const isDual=Boolean(part.hasSecondary||part.secondaryAssignee||part.secondaryAssistant);
    const label=part.time?`${part.time} ${title}`:title;
    add(part.assignee,isStudy?`${label} — Conductor`:isDual?`${label} — Main Hall`:label);
    add(part.assistant,isStudy?`${label} — Reader`:`${label} — Assistant${isDual?" (Main Hall)":""}`);
    add(part.secondaryAssignee,`${label} — Second Hall`);
    add(part.secondaryAssistant,`${label} — Assistant (Second Hall)`);
  }
  return details;
}
async function rebuildHistory(scheduleId:number,weekLabel:string,weekStart:string|undefined,parts:Part[],memberRows?:Array<{id:number;name:string}>){await ensureAssignmentHistoryStorage();await ensureScheduleSoftDeleteStorage();const db=getDb();const meetingDate=scheduledMeetingDate(weekStart,weekLabel);if(!meetingDate)throw new Error("Invalid meeting date");const rowsForLookup=memberRows||await db.select({id:members.id,name:members.name}).from(members);const byName=new Map(rowsForLookup.map(member=>[member.name.trim().toLocaleLowerCase("tl"),member]));const rows:Array<typeof assignmentHistory.$inferInsert>=[];for(const part of parts){const slots=[[part.assignee,"main","main"],[part.assistant,"assistant","main"],[part.secondaryAssignee,"main","second"],[part.secondaryAssistant,"assistant","second"]] as const;for(const [name,assignmentRole,hall] of slots){const member=byName.get((name||"").trim().toLocaleLowerCase("tl"));if(member)rows.push({scheduleId,memberId:member.id,meetingDate,partId:part.id||0,partTitle:part.title||"Meeting part",assignmentRole,hall});}}const clear=db.delete(assignmentHistory).where(eq(assignmentHistory.scheduleId,scheduleId));if(rows.length)await db.batch([clear,...rows.map(row=>db.insert(assignmentHistory).values(row))]);else await clear;return [...new Set(rows.map(row=>row.memberId))];}

export async function GET(request:Request){
  await ensureScheduleSoftDeleteStorage();
  const user=await currentUser();
  if(!user)return Response.json({error:"Unauthorized"},{status:401});
  if(!await canAccessAnyTool(user,["home","workbook","assignments","preview","history"],"view"))return Response.json({error:"No schedule tools are enabled for this account."},{status:403});
  const id=Number(new URL(request.url).searchParams.get("id"));
  if(id){
    const [row]=await getDb().select().from(schedules).where(and(eq(schedules.id,id),isNull(schedules.deletedAt))).limit(1);
    if(!row)return Response.json({error:"Not found"},{status:404});
    return Response.json({schedule:{id:row.id,meta:JSON.parse(row.detailsJson),parts:JSON.parse(row.assignmentsJson),sourceUrl:row.sourceUrl,updatedAt:row.updatedAt}});
  }
  const params=new URL(request.url).searchParams;
  const offset=Math.max(0,Number(params.get("offset"))||0);
  const limit=Math.min(100,Math.max(1,Number(params.get("limit"))||30));
  const weekStartExpression=sql<string>`CASE WHEN json_valid(${schedules.detailsJson}) THEN json_extract(${schedules.detailsJson}, '$.weekStart') ELSE '' END`;
  const yearExpression=sql<string>`substr(${weekStartExpression}, 1, 4)`;
  const yearRows=await getDb().select({year:yearExpression}).from(schedules).where(isNull(schedules.deletedAt)).groupBy(yearExpression).orderBy(desc(yearExpression));
  const rows=await getDb().select({
    id:schedules.id,weekLabel:schedules.weekLabel,bibleReading:schedules.bibleReading,updatedAt:schedules.updatedAt,
    detailsJson:schedules.detailsJson,assignmentsJson:schedules.assignmentsJson
  }).from(schedules).where(isNull(schedules.deletedAt))
    .orderBy(desc(weekStartExpression),desc(schedules.updatedAt))
    .limit(limit+1).offset(offset);
  const hasMore=rows.length>limit;
  const pageRows=rows.slice(0,limit);
  const seen=new Set<string>();
  const uniqueRows=pageRows.filter(row=>{
    const key=row.weekLabel.trim().toLocaleLowerCase("tl");
    if(seen.has(key))return false;
    seen.add(key);
    return true;
  }).map(row=>{
    let meta:Record<string,unknown>={};
    let parts:Part[]=[];
    try{meta=JSON.parse(row.detailsJson) as Record<string,unknown>;}catch{}
    try{const parsed=JSON.parse(row.assignmentsJson) as unknown;parts=Array.isArray(parsed)?parsed as Part[]:[];}catch{}
    const assignedNames=new Set<string>();
    for(const name of [meta.chairman,meta.openingPrayer,meta.closingPrayer,meta.adviser])if(typeof name==="string"&&name.trim())assignedNames.add(name.trim());
    for(const part of parts)for(const name of [part.assignee,part.assistant,part.secondaryAssignee,part.secondaryAssistant])if(typeof name==="string"&&name.trim())assignedNames.add(name.trim());
    return {id:row.id,weekLabel:row.weekLabel,bibleReading:row.bibleReading,updatedAt:row.updatedAt,weekStart:typeof meta.weekStart==="string"?meta.weekStart:"",assignedNames:[...assignedNames]};
  });
  const years=yearRows.map(row=>Number(row.year)).filter(year=>Number.isInteger(year)&&year>0);
  return Response.json({schedules:uniqueRows,nextOffset:offset+pageRows.length,hasMore,years});
}

export async function POST(request:Request){try{await ensureScheduleSoftDeleteStorage();const user=await currentUser();if(!user)return Response.json({error:"Unauthorized"},{status:401});if(user.role!=="admin")return Response.json({error:"Admin only"},{status:403});const body=await request.json() as {id?:number;expectedUpdatedAt?:string;meta?:Record<string,string>;parts?:Part[];sourceUrl?:string};if(!body.meta?.date||!body.meta?.reading)return Response.json({error:"Kulang ang meeting details."},{status:400});const db=getDb();const memberRows=await db.select({id:members.id,name:members.name}).from(members);let existingId=Number(body.id)||0;if(existingId){const [found]=await db.select({id:schedules.id,updatedAt:schedules.updatedAt}).from(schedules).where(and(eq(schedules.id,existingId),isNull(schedules.deletedAt))).limit(1);if(!found){if(body.expectedUpdatedAt!==undefined)return Response.json({error:"SCHEDULE_CONFLICT: This schedule was removed from the cloud. Reopen History to load the latest schedule list."},{status:409});existingId=0;}else if(body.expectedUpdatedAt!==undefined&&found.updatedAt!==body.expectedUpdatedAt){return Response.json({error:"SCHEDULE_CONFLICT: Another admin updated this schedule after you opened it. Reload the latest version before saving."},{status:409});}}if(!existingId){const [sameWeek]=await db.select({id:schedules.id}).from(schedules).where(and(eq(schedules.weekLabel,body.meta.date),isNull(schedules.deletedAt))).orderBy(desc(schedules.updatedAt)).limit(1);existingId=sameWeek?.id||0;}const wasUpdate=Boolean(existingId);let previousAssignedDetails=new Map<number,string[]>();let previousHistoryAvailable=!wasUpdate;if(wasUpdate){try{const [previous]=await db.select({detailsJson:schedules.detailsJson,assignmentsJson:schedules.assignmentsJson}).from(schedules).where(eq(schedules.id,existingId)).limit(1);const previousMeta=JSON.parse(previous.detailsJson) as Record<string,string>;const previousParts=JSON.parse(previous.assignmentsJson) as Part[];previousAssignedDetails=await assignedMemberDetails(previousMeta,Array.isArray(previousParts)?previousParts:[],memberRows);previousHistoryAvailable=true;}catch(error){console.error("Previous assignment recipients read failed",error);}}const values={title:`${body.meta.date} | ${body.meta.reading}`,weekLabel:body.meta.date,bibleReading:body.meta.reading,sourceUrl:body.sourceUrl||"",detailsJson:JSON.stringify(body.meta),assignmentsJson:JSON.stringify(body.parts||[]),ownerId:user.id,updatedAt:new Date().toISOString(),deletedAt:null,deletedBy:null,deleteReason:""};let scheduleId:number;if(existingId){const condition=body.expectedUpdatedAt!==undefined?and(eq(schedules.id,existingId),eq(schedules.updatedAt,body.expectedUpdatedAt),isNull(schedules.deletedAt)):eq(schedules.id,existingId);const [updated]=await db.update(schedules).set(values).where(condition).returning({id:schedules.id});if(!updated&&body.expectedUpdatedAt!==undefined)return Response.json({error:"SCHEDULE_CONFLICT: Another admin updated this schedule while you were saving. Reload the latest version before saving."},{status:409});scheduleId=updated?.id||existingId;}else{const [created]=await db.insert(schedules).values(values).returning({id:schedules.id});scheduleId=created.id;}let historySaved=true;let assignedIds:number[]=[];try{assignedIds=await rebuildHistory(scheduleId,body.meta.date,body.meta.weekStart,body.parts||[],memberRows);}catch(error){historySaved=false;console.error("Assignment history save failed",error);}const assignmentDetails=await assignedMemberDetails(body.meta,body.parts||[],memberRows);const allAssignedIds=[...assignmentDetails.keys()];const noticeDetails=await assignmentNoticeDetails(body.meta,body.parts||[],memberRows);
const currentMemberIds=new Set(allAssignedIds);
const removedMemberIds=wasUpdate&&previousHistoryAvailable?[...previousAssignedDetails.keys()].filter(id=>!currentMemberIds.has(id)):[];
const changedMemberIds=wasUpdate&&previousHistoryAvailable?allAssignedIds.filter(id=>JSON.stringify(assignmentDetails.get(id))!==JSON.stringify(previousAssignedDetails.get(id))):allAssignedIds;
const notifyMemberIds=[...new Set([...changedMemberIds,...removedMemberIds])];
if(notifyMemberIds.length){for(let i=0;i<notifyMemberIds.length;i+=4){await Promise.all(notifyMemberIds.slice(i,i+4).map(async memberId=>{try{
const current=noticeDetails.get(memberId);
const previous=previousAssignedDetails.get(memberId)||[];
const removed=!current&&removedMemberIds.includes(memberId);
const name=current?.name||previousAssignedDetails.get(memberId)?.[0]||"";
if(removed){const [member]=await db.select({name:members.name}).from(members).where(eq(members.id,memberId)).limit(1);if(!member)return;const text={title:`Hello ${member.name}, inalis na ang bahagi mo sa pulong`,body:`Na-update ang iskedyul para sa ${body.meta!.date}. Wala ka nang nakatalagang bahagi.`};await sendPushToAssignedMembers([memberId],{...text,data:{scheduleId:String(scheduleId)}});return;}
if(!current||!current.lines.length)return;
const kind=wasUpdate&&previousAssignedDetails.has(memberId)?"updated":"assigned";
const text=assignmentNoticeText(current.name,body.meta!,current.lines,kind);
await sendPushToAssignedMembers([memberId],{...text,data:{scheduleId:String(scheduleId)}});
}catch(error){console.error("Assignment push notification send failed",error);}}));}}return Response.json({schedule:{id:scheduleId,updatedAt:values.updatedAt},updated:wasUpdate,historySaved},{status:wasUpdate?200:201});}catch(error){console.error("Schedule save failed",error);return Response.json({error:"The schedule could not be saved to the database."},{status:500});}}

export async function DELETE(request:Request){try{await ensureScheduleSoftDeleteStorage();const user=await currentUser();if(!user)return Response.json({error:"Unauthorized"},{status:401});if(user.role!=="admin")return Response.json({error:"Admin only"},{status:403});const url=new URL(request.url);const db=getDb();let historyArchived=true;const archiveHistory=async(ids:number[],deletedAt:string,reason:string)=>{if(!ids.length)return;try{await ensureAssignmentHistoryStorage();await db.update(assignmentHistory).set({voidedAt:deletedAt,voidedBy:user.id,voidReason:reason}).where(inArray(assignmentHistory.scheduleId,ids));}catch(error){historyArchived=false;console.error("Assignment history archive failed",error);}};const reason=(url.searchParams.get("reason")||"Deleted by admin").trim().slice(0,180);const deletedAt=new Date().toISOString();if(url.searchParams.get("all")==="true"){const activeRows=await db.select({id:schedules.id}).from(schedules).where(isNull(schedules.deletedAt));const ids=activeRows.map(row=>row.id);if(ids.length){await db.update(schedules).set({deletedAt,deletedBy:user.id,deleteReason:reason,updatedAt:deletedAt}).where(inArray(schedules.id,ids));await archiveHistory(ids,deletedAt,reason);}const remaining=await db.select({id:schedules.id}).from(schedules).where(isNull(schedules.deletedAt)).limit(1);if(remaining.length)return Response.json({error:"Some saved schedules could not be archived."},{status:500});return Response.json({deleted:true,deletedAll:true,deletedCount:ids.length,remaining:0,rotationRecalculated:true,historyArchived});}const id=Number(url.searchParams.get("id"));if(!id)return Response.json({error:"Invalid schedule."},{status:400});const [row]=await db.select({id:schedules.id,weekLabel:schedules.weekLabel}).from(schedules).where(and(eq(schedules.id,id),isNull(schedules.deletedAt))).limit(1);if(!row)return Response.json({error:"Schedule not found."},{status:404});const allRows=await db.select({id:schedules.id,weekLabel:schedules.weekLabel}).from(schedules).where(isNull(schedules.deletedAt));const normalized=row.weekLabel.trim().replace(/\s+/g," ").toLocaleLowerCase("tl");const ids=allRows.filter(item=>item.weekLabel.trim().replace(/\s+/g," ").toLocaleLowerCase("tl")===normalized).map(item=>item.id);if(ids.length){await db.update(schedules).set({deletedAt,deletedBy:user.id,deleteReason:reason,updatedAt:deletedAt}).where(inArray(schedules.id,ids));await archiveHistory(ids,deletedAt,reason);}const remaining=await db.select({id:schedules.id}).from(schedules).where(and(inArray(schedules.id,ids),isNull(schedules.deletedAt))).limit(1);if(remaining.length)return Response.json({error:"The schedule could not be archived completely."},{status:500});return Response.json({deleted:true,deletedCount:ids.length,rotationRecalculated:true,historyArchived});}catch(error){console.error("Schedule deletion failed",error);return Response.json({error:"The saved schedule could not be archived."},{status:500});}}
