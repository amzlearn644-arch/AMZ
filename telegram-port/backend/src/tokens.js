import { SignJWT, jwtVerify } from "jose";
import { createHash, randomBytes } from "node:crypto";

export function hashRefreshToken(token) {
  return createHash("sha256").update(token).digest("hex");
}

export function newRefreshToken() {
  return randomBytes(48).toString("base64url");
}

export async function createAccessToken(user, config) {
  return new SignJWT({ username: user.username })
    .setProtectedHeader({ alg: "HS256" })
    .setSubject(user.id)
    .setIssuer("rozhinagram-auth")
    .setAudience("rozhinagram-android")
    .setIssuedAt()
    .setExpirationTime(`${config.accessTtl}s`)
    .sign(config.jwtSecret);
}

export async function verifyAccessToken(token, config) {
  const { payload } = await jwtVerify(token, config.jwtSecret, {
    issuer: "rozhinagram-auth",
    audience: "rozhinagram-android"
  });
  if (!payload.sub) throw new Error("Invalid token subject");
  return payload;
}
