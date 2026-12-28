export function loadConfig(env = process.env) {
  if (!env.DATABASE_URL) throw new Error("DATABASE_URL is required");
  if (!env.JWT_SECRET || Buffer.byteLength(env.JWT_SECRET) < 32) {
    throw new Error("JWT_SECRET must contain at least 32 bytes");
  }
  return {
    databaseUrl: env.DATABASE_URL,
    jwtSecret: new TextEncoder().encode(env.JWT_SECRET),
    host: env.HOST || "0.0.0.0",
    port: Number(env.PORT || 8080),
    accessTtl: Number(env.ACCESS_TOKEN_TTL_SECONDS || 900),
    refreshDays: Number(env.REFRESH_TOKEN_TTL_DAYS || 30),
    pushySecretApiKey: env.PUSHY_SECRET_API_KEY || null
  };
}
