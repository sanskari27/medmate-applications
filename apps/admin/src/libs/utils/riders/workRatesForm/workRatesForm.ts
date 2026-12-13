import type { DailyBonusStage, RiderWorkRates } from "../model";

export const RATE_MAX = 100_000;
export const ORDER_MAX = 10_000;
export const STAGE_MAX = 20;

export const ratesInvalid =
  "Enter whole rupee amounts from 0 to 100000. Each bonus stage needs its own order count from 1 to 10000 and a bonus from 0 to 100000.";

export type StageFields = {
  orders: string;
  rupees: string;
};

export function amountField(value: string | null | undefined): string {
  if (value == null || value.trim() === "") return "";
  const trimmed = value.trim();
  const [whole, frac = ""] = trimmed.split(".");
  if (/^\d+$/.test(whole) && [...frac].every((digit) => digit === "0")) return whole;
  return trimmed;
}

export function stageFields(stages: DailyBonusStage[] | null | undefined): StageFields[] {
  return (stages ?? []).map((stage) => ({
    orders: String(stage.orderCount),
    rupees: amountField(stage.bonusRupees),
  }));
}

export function parseWorkRates(fields: {
  perOrder: string;
  perKm: string;
  stages: StageFields[];
}): RiderWorkRates | null {
  const perOrderRupees = parseAmount(fields.perOrder);
  const perKmRupees = parseAmount(fields.perKm);
  if (perOrderRupees === "invalid" || perKmRupees === "invalid") return null;
  if (fields.stages.length > STAGE_MAX) return null;
  const dailyBonuses: DailyBonusStage[] = [];
  const seen = new Set<number>();
  for (const stage of fields.stages) {
    const orderCount = parseCount(stage.orders);
    const bonusRupees = parseAmount(stage.rupees);
    if (orderCount === "invalid" || bonusRupees === "invalid" || bonusRupees === null) return null;
    if (seen.has(orderCount)) return null;
    seen.add(orderCount);
    dailyBonuses.push({ orderCount, bonusRupees });
  }
  dailyBonuses.sort((left, right) => left.orderCount - right.orderCount);
  return { perOrderRupees, perKmRupees, dailyBonuses };
}

function parseAmount(value: string): string | null | "invalid" {
  const trimmed = value.trim();
  if (!trimmed) return null;
  if (!/^\d+$/.test(trimmed)) return "invalid";
  if (Number(trimmed) > RATE_MAX) return "invalid";
  return trimmed;
}

function parseCount(value: string): number | "invalid" {
  const trimmed = value.trim();
  if (!/^\d+$/.test(trimmed)) return "invalid";
  const count = Number(trimmed);
  if (count < 1 || count > ORDER_MAX) return "invalid";
  return count;
}
