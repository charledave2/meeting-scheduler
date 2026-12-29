import { getDb } from "../../../db";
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

async function requireAdmin() {
  const user = await getChatGPTUser();
  return user?.role === "admin" ? user : null;
}

export async function GET() {
  if (!await requireAdmin()) {
    return Response.json({ error: "Admin only" }, { status: 403 });
  }

  const db = getDb();
  const [
    userRows,
    memberRows,
    scheduleRows,
    assignmentRows,
    importAuditRows,
    weekendScheduleRows,
    weekendEligibilityRows,
    hostGroupRows,
    appSettingsRows,
  ] = await Promise.all([
    db.select().from(users),
    db.select().from(members),
    db.select().from(schedules),
    db.select().from(assignmentHistory),
    db.select().from(participantImportAudits),
    db.select().from(weekendSchedules),
    db.select().from(weekendEligibility),
    db.select().from(hostGroups),
    db.select().from(appSettings),
  ]);
  const exportedAt = new Date().toISOString();
  const filename = `meeting-scheduler-backup-${exportedAt.slice(0, 10)}.json`;

  return new Response(JSON.stringify({
    format: "meeting-scheduler-backup",
    version: 1,
    exportedAt,
    data: {
      users: userRows,
      members: memberRows,
      schedules: scheduleRows,
      assignmentHistory: assignmentRows,
      participantImportAudits: importAuditRows,
      weekendSchedules: weekendScheduleRows,
      weekendEligibility: weekendEligibilityRows,
      hostGroups: hostGroupRows,
      appSettings: appSettingsRows,
    },
  }, null, 2), {
    headers: {
      "content-type": "application/json; charset=utf-8",
      "content-disposition": `attachment; filename="${filename}"`,
      "cache-control": "no-store",
    },
  });
}
