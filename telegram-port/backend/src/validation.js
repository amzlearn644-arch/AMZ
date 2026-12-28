export function normalizePhone(value) {
  const phone = String(value ?? "").trim();
  if (!/^09[0-9]{9}$/.test(phone)) throw new Error("شماره تلفن باید ۱۱ رقم و با ۰۹ شروع شود.");
  return phone;
}

export function normalizeUsername(value) {
  const username = String(value ?? "").trim().replace(/^@/, "").toLowerCase();
  if (!/^[a-z0-9_]{3,32}$/.test(username)) {
    throw new Error("نام کاربری باید ۳ تا ۳۲ نویسه و فقط شامل حروف انگلیسی، عدد یا زیرخط باشد.");
  }
  return username;
}

export function validatePassword(value) {
  if (typeof value !== "string" || value.length < 8 || value.length > 128) {
    throw new Error("رمز عبور باید بین ۸ تا ۱۲۸ نویسه باشد.");
  }
  return value;
}

export function normalizeIdentifier(value) {
  const id = String(value ?? "").trim().replace(/^@/, "").toLowerCase();
  if (/^09[0-9]{9}$/.test(id)) return { kind: "phone", value: id };
  if (/^[a-z0-9_]{3,32}$/.test(id)) return { kind: "username", value: id };
  throw new Error("شماره تلفن یا نام کاربری معتبر نیست.");
}
