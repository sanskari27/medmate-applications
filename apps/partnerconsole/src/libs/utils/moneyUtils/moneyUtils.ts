export function inr(amount: string | number) {
  const text = typeof amount === "number" ? amount.toFixed(2) : String(amount).trim();
  const negative = text.startsWith("-");
  const parsed = Number(negative ? text.slice(1) : text);
  const value = Number.isFinite(parsed) ? parsed : 0;
  const body = value.toLocaleString("en-IN", {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
  });
  return negative ? `-₹${body}` : `₹${body}`;
}
