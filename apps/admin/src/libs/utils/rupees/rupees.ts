function paise(value: string): number {
  return Math.round(Number(value) * 100);
}

/** Adds decimal rupee strings in paise, so no rounding error can enter a money total. */
export function sumRupees(values: string[]): string {
  return (values.reduce((total, value) => total + paise(value), 0) / 100).toFixed(2);
}

/** Says why a deposit cannot be recorded, or null when it can. */
export function depositProblem(amount: string, held: string): string | null {
  const value = amount.trim();
  if (!/^\d+(\.\d{1,2})?$/.test(value) || paise(value) === 0) return "Enter an amount in rupees";
  if (paise(value) > paise(held)) return "Amount is more than the cash the rider holds";
  return null;
}
