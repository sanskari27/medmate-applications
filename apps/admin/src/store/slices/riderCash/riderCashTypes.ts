import { idle, type AsyncState } from "@/libs/types/asyncState";
import type { CashDeposit, CashHolding, Cashout, CashoutResult } from "@/libs/types/riderCash";

export type RiderCashState = {
  held: AsyncState<{ riders: CashHolding[] }>;
  cashouts: AsyncState<{ cashouts: Cashout[] }>;
  deposit: AsyncState<CashDeposit>;
  decision: AsyncState<CashoutResult>;
};

export const riderCashInitialState: RiderCashState = {
  held: idle(),
  cashouts: idle(),
  deposit: idle(),
  decision: idle(),
};
