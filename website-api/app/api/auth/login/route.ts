import { eq } from "drizzle-orm";
import { getDb } from "../../../../db";
import { authAccounts } from "../../../../db/schema";
import { ensureAccountMemberStorage } from "../../../account-member-storage";
import {
  assertSameOrigin,
  createSession,
  hashPassword,
  normalizeUsername,
  PASSWORD_ITERATIONS,
  sessionCookie,
  verifyPassword,
} from "../../../chatgpt-auth";
import { enforceRateLimit } from "../../../rate-limit";

const DUMMY_SALT = "00000000000000000000000000000000";

export async function POST(request: Request) {
  if (!assertSameOrigin(request)) {
    return Response.json({ error: "Invalid request." }, { status: 403 });
  }
  const limited = await enforceRateLimit(request, "AUTH_RATE_LIMITER", "login");
  if (limited) return limited;

  let body: { username?: string; password?: string; returnTo?: string };
  try {
    body = (await request.json()) as { username?: string; password?: string; returnTo?: string };
  } catch {
    return Response.json({ error: "Invalid request body." }, { status: 400 });
  }

  await ensureAccountMemberStorage();
  const username = normalizeUsername(body.username || "");
  const password = body.password || "";
  const db = getDb();
  const [account] = await db.select().from(authAccounts).where(eq(authAccounts.username, username)).limit(1);
  const generic = "Incorrect username or password.";

  if (!account || account.status !== "active" || !account.passwordHash || !account.passwordSalt) {
    // Burn comparable PBKDF2 CPU time so unknown usernames are harder to distinguish by latency.
    await hashPassword(password || "invalid-password", DUMMY_SALT, PASSWORD_ITERATIONS);
    return Response.json({ error: generic }, { status: 401 });
  }

  if (account.lockedUntil && account.lockedUntil > new Date().toISOString()) {
    return Response.json({ error: "Too many attempts. Try again in 15 minutes." }, { status: 429 });
  }

  const valid = await verifyPassword(password, account.passwordHash, account.passwordSalt, account.passwordIterations);
  if (!valid) {
    const failed = account.failedAttempts + 1;
    await db
      .update(authAccounts)
      .set({
        failedAttempts: failed >= 5 ? 0 : failed,
        lockedUntil: failed >= 5 ? new Date(Date.now() + 15 * 60_000).toISOString() : null,
      })
      .where(eq(authAccounts.id, account.id));
    return Response.json({ error: generic }, { status: 401 });
  }

  await db
    .update(authAccounts)
    .set({ failedAttempts: 0, lockedUntil: null, lastLoginAt: new Date().toISOString() })
    .where(eq(authAccounts.id, account.id));

  const session = await createSession(account.id);
  const requested = body.returnTo?.startsWith("/") && !body.returnTo.startsWith("//") ? body.returnTo : "/";
  return Response.json(
    { redirectTo: account.mustChangePassword ? "/change-password" : requested },
    { headers: { "set-cookie": sessionCookie(session.token, session.expiresAt), "cache-control": "no-store" } },
  );
}

