const MOBILE = /^[6-9]\d{9}$/;

export function nationalPhoneDigits(value: string): string {
  let digits = value.replace(/\D/g, "");
  if (digits.startsWith("0")) digits = digits.slice(1);
  if (digits.startsWith("91") && digits.length >= 12) digits = digits.slice(2);
  return digits.slice(0, 10);
}

export function isValidMobile(value: string): boolean {
  return MOBILE.test(nationalPhoneDigits(value));
}

export function displayPhone(phone: string): string {
  const ten = nationalPhoneDigits(phone);
  if (ten.length !== 10) return phone.trim() || "—";
  return `+91 ${ten.slice(0, 5)} ${ten.slice(5)}`;
}
