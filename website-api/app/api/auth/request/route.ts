import { eq } from "drizzle-orm";
import { getDb } from "../../../../db";
import { authAccounts } from "../../../../db/schema";
import { assertSameOrigin, normalizeUsername, validUsername } from "../../../chatgpt-auth";
import { enforceRateLimit } from "../../../rate-limit";

export async function POST(request: Request) {
  if (!assertSameOrigin(request)) {
    return Response.json({ error: "Invalid request." }, { status: 403 });
  }
  const limited = await enforceRateLimit(request, "REQUEST_RATE_LIMITER", "request");
  if (limited) return limited;

  let body: { displayName?: string; username?: string; requestNote?: string };
  try {
    body = (await request.json()) as { displayName?: string; username?: string; requestNote?: string };
  } catch {
    return Response.json({ error: "Invalid request body." }, { status: 400 });
  }

  const displayName = body.displayName?.trim().replace(/\s+/g, " ") || "";
  const username = normalizeUsername(body.username || "");
  if (displayName.length < 2 || displayName.length > 80 || !validUsername(username)) {
    return Response.json(
      { error: "Enter your full name and a username using 3–32 letters, numbers, dots, dashes, or underscores." },
      { status: 400 },
    );
  }

  const db = getDb();
  const [existing] = await db
    .select({ status: authAccounts.status })
    .from(authAccounts)
    .where(eq(authAccounts.username, username))
    .limit(1);

  if (existing) {
    return Response.json(
      { error: existing.status === "requested" ? "This username already has a pending request." : "This username is unavailable." },
      { status: 409 },
    );
  }

  await db.insert(authAccounts).values({
    username,
    displayName,
    requestNote: (body.requestNote || "").trim().slice(0, 300),
    status: "requested",
  });
  return Response.json(
    { message: "Request sent. Ask the admin for approval and your temporary password." },
    { status: 201 },
  );
}

