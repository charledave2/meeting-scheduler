import { count, eq } from "drizzle-orm";
import { getDb, getRuntimeEnv } from "../../../../db";
import { authAccounts, users } from "../../../../db/schema";
import {
  assertSameOrigin,
  createSession,
  getBootstrapIdentity,
  hashPassword,
  normalizeUsername,
  sessionCookie,
  validPassword,
  validUsername,
} from "../../../chatgpt-auth";

export async function POST(request: Request) {
  if (!assertSameOrigin(request)) {
    return Response.json({ error: "Invalid request." }, { status: 403 });
  }
  if (!(await getBootstrapIdentity())) {
    return Response.json({ error: "Admin verification is required." }, { status: 403 });
  }

  let body: { displayName?: string; username?: string; password?: string };
  try {
    body = (await request.json()) as { displayName?: string; username?: string; password?: string };
  } catch {
    return Response.json({ error: "Invalid request body." }, { status: 400 });
  }

  const db = getDb();
  const [{ total }] = await db.select({ total: count() }).from(authAccounts);
  if (total > 0) {
    return Response.json({ error: "Setup is already complete." }, { status: 409 });
  }

  const displayName = body.displayName?.trim().replace(/\s+/g, " ") || "";
  const username = normalizeUsername(body.username || "");
  const password = body.password || "";
  if (!displayName || !validUsername(username) || !validPassword(password)) {
    return Response.json(
      { error: "Enter a name, a valid username, and a password of at least 10 characters." },
      { status: 400 },
    );
  }

  const credentials = await hashPassword(password);
  const email = (getRuntimeEnv().ADMIN_EMAIL || `${username}@local.invalid`).trim().toLowerCase();
  let [user] = await db.select().from(users).where(eq(users.email, email)).limit(1);
  if (user) {
    [user] = await db.update(users).set({ displayName, role: "admin" }).where(eq(users.id, user.id)).returning();
  } else {
    [user] = await db.insert(users).values({ email, displayName, role: "admin" }).returning();
  }

  const [account] = await db
    .insert(authAccounts)
    .values({
      userId: user.id,
      username,
      displayName,
      passwordHash: credentials.hash,
      passwordSalt: credentials.salt,
      passwordIterations: credentials.iterations,
      status: "active",
      approvedAt: new Date().toISOString(),
    })
    .returning();

  const session = await createSession(account.id);
  return Response.json(
    { redirectTo: "/" },
    { headers: { "set-cookie": sessionCookie(session.token, session.expiresAt), "cache-control": "no-store" } },
  );
}

