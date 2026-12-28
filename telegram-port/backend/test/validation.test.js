import test from "node:test";
import assert from "node:assert/strict";
import { normalizeIdentifier, normalizePhone, normalizeUsername, validatePassword } from "../src/validation.js";
import { loadConfig } from "../src/config.js";

test("accepts Iranian mobile format and rejects malformed phone", () => {
  assert.equal(normalizePhone("09123456789"), "09123456789");
  assert.throws(() => normalizePhone("9123456789"));
});

test("normalizes usernames and enforces allowed characters", () => {
  assert.equal(normalizeUsername("@Amin_123"), "amin_123");
  assert.throws(() => normalizeUsername("ab"));
  assert.throws(() => normalizeUsername("name with spaces"));
});

test("login identifier accepts phone or username", () => {
  assert.deepEqual(normalizeIdentifier("09123456789"), { kind: "phone", value: "09123456789" });
  assert.deepEqual(normalizeIdentifier("@Amin_1"), { kind: "username", value: "amin_1" });
  assert.throws(() => normalizeIdentifier("!bad"));
});

test("password length boundaries are enforced", () => {
  assert.equal(validatePassword("12345678"), "12345678");
  assert.throws(() => validatePassword("short"));
  assert.throws(() => validatePassword("x".repeat(129)));
});

test("server refuses weak or missing JWT secret", () => {
  assert.throws(() => loadConfig({ DATABASE_URL: "postgres://localhost/db", JWT_SECRET: "too-short" }));
});

test("Pushy secret key is optional and stays in backend configuration", () => {
  const base = { DATABASE_URL: "postgres://localhost/db", JWT_SECRET: "x".repeat(40) };
  assert.equal(loadConfig(base).pushySecretApiKey, null);
  assert.equal(loadConfig({ ...base, PUSHY_SECRET_API_KEY: "server-only-secret" }).pushySecretApiKey, "server-only-secret");
});
