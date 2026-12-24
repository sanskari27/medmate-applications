function paise(value: string): number {
  return Math.round(Number(value) * 100);
}

/** Adds decimal rupee strings in paise, so no rounding error can enter a money total. */
export function sumRupees(values: string[]): string {
  return (values.reduce((total, value) => total + paise(value), 0) / 100).toFixed(2);
}

export function isMore(value: string, than: string): boolean {
  return paise(value) > paise(than);
}

/** Says why this amount cannot be recorded, or null when it can. `high` is for more than `most`. */
export function depositProblem(
  amount: string,
  most: string,
  high = "Amount is more than the cash the rider holds",
): string | null {
  const value = amount.trim();
  if (!/^\d+(\.\d{1,2})?$/.test(value) || paise(value) === 0) return "Enter an amount in rupees";
  if (isMore(value, most)) return high;
  return null;
}

/** The one way to write an amount: "105000.00" becomes "₹1,05,000.00". The digits stay as sent. */
export function rupees(value: string): string {
  const [whole, ...rest] = value.split(".");
  const grouped = whole.replace(/\B(?=(\d\d)*\d{3}$)/g, ",");
  const amount = [grouped, ...rest].join(".");
  return amount.startsWith("-") ? `-₹${amount.slice(1)}` : `₹${amount}`;
}
