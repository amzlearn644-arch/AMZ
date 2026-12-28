import test from "node:test";
import assert from "node:assert/strict";
import { createAccessToken, verifyAccessToken, hashRefreshToken, newRefreshToken } from "../src/tokens.js";

const config = {
  jwtSecret: new TextEncoder().encode("a-secure-test-secret-with-at-least-32-bytes"),
  accessTtl: 900
};

test("access tokens are issued for the Rozhinagram Android audience", async () => {
  const token = await createAccessToken(
    { id: "user-123", username: "amin" },
    config
  );
  const payload = await verifyAccessToken(token, config);
  assert.equal(payload.sub, "user-123");
  assert.equal(payload.username, "amin");
});

test("access tokens reject a different signing secret", async () => {
  const token = await createAccessToken(
    { id: "user-123", username: "amin" },
    config
  );
  await assert.rejects(() => verifyAccessToken(token, {
    ...config,
    jwtSecret: new TextEncoder().encode("a-different-secret-with-at-least-32-bytes")
  }));
});

test("refresh tokens are high entropy and stored through a one-way hash", () => {
  const first = newRefreshToken();
  const second = newRefreshToken();
  assert.notEqual(first, second);
  assert.equal(hashRefreshToken(first), hashRefreshToken(first));
  assert.notEqual(hashRefreshToken(first), first);
  assert.equal(hashRefreshToken(first).length, 64);
});
