import type { RiderWorkRates } from "./model";

export const RATE_MAX = 100_000;

export const ratesInvalid =
  "Enter a whole number of rupees from 0 to 100000, or leave the field blank.";

export function amountField(value: number | null | undefined): string {
  return typeof value === "number" ? String(value) : "";
}

export function parseWorkRates(fields: {
  perOrder: string;
  perKm: string;
  dailyBonus: string;
}): RiderWorkRates | null {
  const perOrderRupees = parseAmount(fields.perOrder);
  const perKmRupees = parseAmount(fields.perKm);
  const dailyBonusRupees = parseAmount(fields.dailyBonus);
  if (perOrderRupees === "invalid" || perKmRupees === "invalid" || dailyBonusRupees === "invalid") {
    return null;
  }
  return { perOrderRupees, perKmRupees, dailyBonusRupees };
}

function parseAmount(value: string): number | null | "invalid" {
  const trimmed = value.trim();
  if (!trimmed) return null;
  if (!/^\d+$/.test(trimmed)) return "invalid";
  const amount = Number(trimmed);
  if (amount > RATE_MAX) return "invalid";
  return amount;
}
