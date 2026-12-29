import { getRuntimeEnv } from "../db";

export async function enforceRateLimit(
  request: Request,
  binding: "AUTH_RATE_LIMITER" | "REQUEST_RATE_LIMITER",
  scope: string,
): Promise<Response | null> {
  const limiter = getRuntimeEnv()[binding];
  if (!limiter) return null;

  const ip = request.headers.get("cf-connecting-ip")?.trim() || "unknown";
  const { success } = await limiter.limit({ key: `${scope}:${ip}` });
  if (!success) {
    return Response.json(
      { error: "Too many requests. Please wait a minute and try again." },
      { status: 429, headers: { "retry-after": "60", "cache-control": "no-store" } },
    );
  }
  return null;
}
