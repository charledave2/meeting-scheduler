import { and, eq } from "drizzle-orm";
import { getDb, getRuntimeEnv } from "../../../db";
import {
  appSettings,
  assignmentHistory,
  hostGroups,
  members,
  participantImportAudits,
  schedules,
  users,
  weekendEligibility,
  weekendSchedules,
} from "../../../db/schema";
import { getChatGPTUser } from "../../chatgpt-auth";

type Backup = {
  format?: string;
  version?: number;
  data?: {
    users?: Array<Record<string, unknown>>;
    members?: Array<Record<string, unknown>>;
    schedules?: Array<Record<string, unknown>>;
    assignmentHistory?: Array<Record<string, unknown>>;
    participantImportAudits?: Array<Record<string, unknown>>;
    weekendSchedules?: Array<Record<string, unknown>>;
    weekendEligibility?: Array<Record<string, unknown>>;
    hostGroups?: Array<Record<string, unknown>>;
    appSettings?: Array<Record<string, unknown>>;
  };
};

async function requireAdmin() {
  const user = await getChatGPTUser();
  return user?.role === "admin" ? user : null;
}

const value = (row: Record<string, unknown>, camel: string, snake: string) => row[camel] ?? row[snake];
const stringValue = (row: Record<string, unknown>, camel: string, snake: string, fallback = "") => {
  const result = value(row, camel, snake);
  return typeof result === "string" ? result : fallback;
};
const nullableStringValue = (row: Record<string, unknown>, camel: string, snake: string): string | null => {
  const result = value(row, camel, snake);
  return typeof result === "string" && result.length > 0 ? result : null;
};
const numberValue = (row: Record<string, unknown>, key: string) => typeof row[key] === "number" ? row[key] as number : Number(row[key]) || 0;

export async function POST(request: Request) {
  const admin = await requireAdmin();
  if (!admin) return Response.json({ error: "Admin only" }, { status: 403 });

  const declaredLength = Number(request.headers.get("content-length") || 0);
  if (declaredLength > 2_000_000) return Response.json({ error: "Backup file is too large." }, { status: 413 });
  const raw = await request.text();
  if (new TextEncoder().encode(raw).byteLength > 2_000_000) return Response.json({ error: "Backup file is too large." }, { status: 413 });
  let backup: Backup;
  try { backup = JSON.parse(raw) as Backup; }
  catch { return Response.json({ error: "Backup file is not valid JSON." }, { status: 400 }); }
  if (backup.format !== "meeting-scheduler-backup" || backup.version !== 1 || !backup.data) {
    return Response.json({ error: "This is not a valid Meeting Scheduler backup file." }, { status: 400 });
  }
  const rowLimits = {
    users: 500,
    members: 5000,
    schedules: 1000,
    assignmentHistory: 20000,
    participantImportAudits: 5000,
    weekendSchedules: 500,
    weekendEligibility: 5000,
    hostGroups: 500,
    appSettings: 10,
  } as const;
  for (const [key, limit] of Object.entries(rowLimits)) {
    const rows = backup.data[key as keyof typeof rowLimits];
    if (rows !== undefined && (!Array.isArray(rows) || rows.length > limit)) {
      return Response.json({ error: `Backup contains too many ${key} rows.` }, { status: 400 });
    }
  }

  for (const rows of Object.values(backup.data)) {
    if (!Array.isArray(rows) || rows.some(row => !row || typeof row !== "object" || Array.isArray(row))) {
      return Response.json({ error: "Backup contains an invalid record." }, { status: 400 });
    }
  }
  // These values identify restored records on a retry. Validate before writing anything.
  if (backup.data.schedules?.some(row => !stringValue(row, "updatedAt", "updated_at")) ||
      backup.data.participantImportAudits?.some(row => !stringValue(row, "createdAt", "created_at"))) {
    return Response.json({ error: "Backup is missing a record timestamp." }, { status: 400 });
  }

  const db = getDb();
  const userIdMap = new Map<number, number>();
  const memberIdMap = new Map<number, number>();
  const scheduleIdMap = new Map<number, number>();
  let restoredUsers = 0;
  let restoredMembers = 0;
  let restoredSchedules = 0;
  let restoredAudits = 0;
  let restoredWeekendSchedules = 0;
  let restoredWeekendEligibility = 0;
  let restoredHostGroups = 0;
  let restoredSettings = 0;
  const adminEmail = (getRuntimeEnv().ADMIN_EMAIL || "").toLowerCase();

  for (const row of backup.data.users ?? []) {
    const email = stringValue(row, "email", "email").trim().toLowerCase();
    if (!email) continue;
    let [target] = await db.select().from(users).where(eq(users.email, email)).limit(1);
    const backedUpRole = stringValue(row, "role", "role");
    const role = email === adminEmail ? "admin" : backedUpRole === "scheduler" ? "scheduler" : "viewer";
    const displayName = stringValue(row, "displayName", "display_name", email);
    if (!target) {
      [target] = await db.insert(users).values({ email, displayName, role }).returning();
      restoredUsers++;
    } else if (target.displayName !== displayName || target.role !== role) {
      [target] = await db.update(users).set({ displayName, role }).where(eq(users.id, target.id)).returning();
      restoredUsers++;
    }
    const oldId = numberValue(row, "id");
    if (oldId) userIdMap.set(oldId, target.id);
  }

  const existingMembers = await db.select().from(members);
  const normalize = (name: string) => name.trim().replace(/\s+/g, " ").toLowerCase();
  const membersByName = new Map(existingMembers.map(member => [normalize(member.name), member]));
  const pendingMembers = new Map<string, typeof members.$inferInsert>();
  const oldMemberNames = new Map<number, string>();
  for (const row of backup.data.members ?? []) {
    const name = stringValue(row, "name", "name").trim().replace(/\s+/g, " ");
    if (!name) continue;
    const appointment = ["elder", "ministerial", "publisher"].includes(stringValue(row, "appointment", "appointment")) ? stringValue(row, "appointment", "appointment") as "elder" | "ministerial" | "publisher" : "publisher";
    const serviceStatus = stringValue(row, "serviceStatus", "service_status") === "regular_pioneer" ? "regular_pioneer" as const : "none" as const;
    const rawGender = stringValue(row, "gender", "gender");
    const gender = ["brother", "sister", "unspecified"].includes(rawGender) ? rawGender as "brother" | "sister" | "unspecified" : "unspecified";
    const unbaptized = value(row, "unbaptized", "unbaptized") === true || value(row, "unbaptized", "unbaptized") === 1;
    const createdBy = userIdMap.get(numberValue(row, "createdBy") || numberValue(row, "created_by")) ?? admin.userId;
    const active = value(row, "active", "active") !== false && value(row, "active", "active") !== 0;
    const key = normalize(name);
    pendingMembers.set(key, { name, appointment, serviceStatus, gender, active, unbaptized, createdBy });
    const oldId = numberValue(row, "id");
    if (oldId) oldMemberNames.set(oldId, key);
  }
  const newMembers: (typeof members.$inferInsert)[] = [];
  for (const [key, desired] of pendingMembers) {
    const existing = membersByName.get(key);
    if (!existing) {
      newMembers.push(desired);
      continue;
    }
    const changes = {
      name: desired.name,
      appointment: desired.appointment,
      serviceStatus: desired.serviceStatus,
      gender: desired.gender,
      active: desired.active,
      unbaptized: desired.unbaptized,
    };
    if (Object.entries(changes).some(([field, fieldVal]) => existing[field as keyof typeof existing] !== fieldVal)) {
      await db.update(members).set(changes).where(eq(members.id, existing.id));
      restoredMembers++;
    }
  }
  // Keep multi-row inserts below D1's bound-parameter limit.
  for (let index = 0; index < newMembers.length; index += 8) {
    const saved = await db.insert(members).values(newMembers.slice(index, index + 8)).returning();
    for (const member of saved) membersByName.set(normalize(member.name), member);
    restoredMembers += saved.length;
  }
  for (const [oldId, key] of oldMemberNames) {
    const saved = membersByName.get(key);
    if (saved) memberIdMap.set(oldId, saved.id);
  }

  for (const row of backup.data.schedules ?? []) {
    const title = stringValue(row, "title", "title");
    const updatedAt = stringValue(row, "updatedAt", "updated_at");
    if (!title) continue;
    const [existing] = await db.select({ id: schedules.id }).from(schedules).where(and(eq(schedules.title, title), eq(schedules.updatedAt, updatedAt))).limit(1);
    if (existing) { const oldId = numberValue(row, "id"); if (oldId) scheduleIdMap.set(oldId, existing.id); continue; }
    const ownerId = userIdMap.get(numberValue(row, "ownerId") || numberValue(row, "owner_id")) ?? admin.userId;
    const rawDeletedBy = numberValue(row, "deletedBy") || numberValue(row, "deleted_by");
    const [createdSchedule] = await db.insert(schedules).values({
      title,
      weekLabel: stringValue(row, "weekLabel", "week_label"),
      bibleReading: stringValue(row, "bibleReading", "bible_reading"),
      sourceUrl: stringValue(row, "sourceUrl", "source_url"),
      detailsJson: stringValue(row, "detailsJson", "details_json", "{}"),
      assignmentsJson: stringValue(row, "assignmentsJson", "assignments_json", "{}"),
      ownerId,
      createdAt: stringValue(row, "createdAt", "created_at", new Date().toISOString()),
      updatedAt: updatedAt || new Date().toISOString(),
      deletedAt: nullableStringValue(row, "deletedAt", "deleted_at"),
      deletedBy: rawDeletedBy ? (userIdMap.get(rawDeletedBy) ?? admin.userId) : null,
      deleteReason: stringValue(row, "deleteReason", "delete_reason"),
    }).returning({ id: schedules.id });
    const oldId = numberValue(row, "id");
    if (oldId) scheduleIdMap.set(oldId, createdSchedule.id);
    restoredSchedules++;
  }

  for (const row of backup.data.assignmentHistory ?? []) {
    const scheduleId = scheduleIdMap.get(numberValue(row, "scheduleId") || numberValue(row, "schedule_id"));
    const memberId = memberIdMap.get(numberValue(row, "memberId") || numberValue(row, "member_id"));
    if (!scheduleId || !memberId) continue;
    const partId = numberValue(row, "partId") || numberValue(row, "part_id");
    const assignmentRole = stringValue(row, "assignmentRole", "assignment_role") === "assistant" ? "assistant" as const : "main" as const;
    const hall = stringValue(row, "hall", "hall") === "second" ? "second" as const : "main" as const;
    const [existing] = await db.select({ id: assignmentHistory.id }).from(assignmentHistory).where(and(
      eq(assignmentHistory.scheduleId, scheduleId),
      eq(assignmentHistory.memberId, memberId),
      eq(assignmentHistory.partId, partId),
      eq(assignmentHistory.assignmentRole, assignmentRole),
      eq(assignmentHistory.hall, hall),
    )).limit(1);
    if (!existing) {
      const rawVoidedBy = numberValue(row, "voidedBy") || numberValue(row, "voided_by");
      await db.insert(assignmentHistory).values({
        scheduleId,
        memberId,
        meetingDate: stringValue(row, "meetingDate", "meeting_date"),
        partId,
        partTitle: stringValue(row, "partTitle", "part_title", "Meeting part"),
        assignmentRole,
        hall,
        voidedAt: nullableStringValue(row, "voidedAt", "voided_at"),
        voidedBy: rawVoidedBy ? (userIdMap.get(rawVoidedBy) ?? admin.userId) : null,
        voidReason: stringValue(row, "voidReason", "void_reason"),
      });
    }
  }

  for (const row of backup.data.participantImportAudits ?? []) {
    const sourceUrl = stringValue(row, "sourceUrl", "source_url");
    const createdAt = stringValue(row, "createdAt", "created_at");
    const [existing] = await db.select({ id: participantImportAudits.id }).from(participantImportAudits).where(and(eq(participantImportAudits.sourceUrl, sourceUrl), eq(participantImportAudits.createdAt, createdAt))).limit(1);
    if (existing) continue;
    await db.insert(participantImportAudits).values({
      sourceUrl,
      sheetTitle: stringValue(row, "sheetTitle", "sheet_title"),
      tabName: stringValue(row, "tabName", "tab_name"),
      addedCount: numberValue(row, "addedCount") || numberValue(row, "added_count"),
      updatedCount: numberValue(row, "updatedCount") || numberValue(row, "updated_count"),
      unchangedCount: numberValue(row, "unchangedCount") || numberValue(row, "unchanged_count"),
      skippedCount: numberValue(row, "skippedCount") || numberValue(row, "skipped_count"),
      detailsJson: stringValue(row, "detailsJson", "details_json", "{}"),
      importedBy: userIdMap.get(numberValue(row, "importedBy") || numberValue(row, "imported_by")) ?? admin.userId,
      createdAt: createdAt || new Date().toISOString(),
    });
    restoredAudits++;
  }

  for (const row of backup.data.weekendSchedules ?? []) {
    const monthKey = stringValue(row, "monthKey", "month_key").trim();
    if (!monthKey) continue;
    const status = stringValue(row, "status", "status") === "published" ? "published" as const : "draft" as const;
    const ownerId = userIdMap.get(numberValue(row, "ownerId") || numberValue(row, "owner_id")) ?? admin.userId;
    const rawDeletedBy = numberValue(row, "deletedBy") || numberValue(row, "deleted_by");
    const [existing] = await db.select({ id: weekendSchedules.id }).from(weekendSchedules).where(eq(weekendSchedules.monthKey, monthKey)).limit(1);
    if (existing) continue;
    await db.insert(weekendSchedules).values({
      monthKey,
      monthLabel: stringValue(row, "monthLabel", "month_label", monthKey),
      status,
      assignmentsJson: stringValue(row, "assignmentsJson", "assignments_json", "[]"),
      ownerId,
      createdAt: stringValue(row, "createdAt", "created_at", new Date().toISOString()),
      updatedAt: stringValue(row, "updatedAt", "updated_at", new Date().toISOString()),
      deletedAt: nullableStringValue(row, "deletedAt", "deleted_at"),
      deletedBy: rawDeletedBy ? (userIdMap.get(rawDeletedBy) ?? admin.userId) : null,
      deleteReason: stringValue(row, "deleteReason", "delete_reason"),
    });
    restoredWeekendSchedules++;
  }

  for (const row of backup.data.weekendEligibility ?? []) {
    const memberId = memberIdMap.get(numberValue(row, "memberId") || numberValue(row, "member_id"));
    const quarry = stringValue(row, "quarry", "quarry");
    const duty = stringValue(row, "duty", "duty");
    if (!memberId || (quarry !== "A" && quarry !== "B") || (duty !== "chairman" && duty !== "reader")) continue;
    const [existing] = await db.select({ id: weekendEligibility.id }).from(weekendEligibility).where(and(
      eq(weekendEligibility.memberId, memberId),
      eq(weekendEligibility.quarry, quarry),
      eq(weekendEligibility.duty, duty),
    )).limit(1);
    if (existing) continue;
    await db.insert(weekendEligibility).values({ memberId, quarry, duty });
    restoredWeekendEligibility++;
  }

  for (const row of backup.data.hostGroups ?? []) {
    const name = stringValue(row, "name", "name").trim().replace(/\s+/g, " ");
    if (!name) continue;
    const active = value(row, "active", "active") !== false && value(row, "active", "active") !== 0;
    const [existing] = await db.select().from(hostGroups).where(eq(hostGroups.name, name)).limit(1);
    if (!existing) {
      await db.insert(hostGroups).values({ name, active });
      restoredHostGroups++;
    } else if (existing.active !== active) {
      await db.update(hostGroups).set({ active }).where(eq(hostGroups.id, existing.id));
      restoredHostGroups++;
    }
  }

  const backedUpSettings = backup.data.appSettings?.[0];
  if (backedUpSettings) {
    const schedulerCanEditParticipants =
      value(backedUpSettings, "schedulerCanEditParticipants", "scheduler_can_edit_participants") === true ||
      value(backedUpSettings, "schedulerCanEditParticipants", "scheduler_can_edit_participants") === 1;
    const [existing] = await db.select().from(appSettings).limit(1);
    if (!existing) {
      await db.insert(appSettings).values({ schedulerCanEditParticipants, updatedAt: new Date().toISOString() });
      restoredSettings++;
    } else if (existing.schedulerCanEditParticipants !== schedulerCanEditParticipants) {
      await db.update(appSettings).set({ schedulerCanEditParticipants, updatedAt: new Date().toISOString() }).where(eq(appSettings.id, existing.id));
      restoredSettings++;
    }
  }

  return Response.json({
    summary: {
      users: restoredUsers,
      members: restoredMembers,
      schedules: restoredSchedules,
      audits: restoredAudits,
      weekendSchedules: restoredWeekendSchedules,
      weekendEligibility: restoredWeekendEligibility,
      hostGroups: restoredHostGroups,
      appSettings: restoredSettings,
    },
  });
}
