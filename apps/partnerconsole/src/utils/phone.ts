export function displayPhone(phone: string): string {
  const digits = phone.replace(/\D/g, "");
  const ten = digits.length > 10 ? digits.slice(-10) : digits;
  if (ten.length !== 10) return phone.trim() || "—";
  return `+91 ${ten.slice(0, 5)} ${ten.slice(5)}`;
}
