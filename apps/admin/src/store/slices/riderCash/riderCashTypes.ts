import { idle, type AsyncState } from "@/libs/types/asyncState";
import type {
  CashAccount,
  CashoutDetail,
  CashoutPage,
  CashPage,
  RiderStatement,
} from "@/libs/types/riderCash";

export type RiderCashState = {
  held: AsyncState<CashPage>;
  account: AsyncState<CashAccount>;
  statement: AsyncState<RiderStatement>;
  cashouts: AsyncState<CashoutPage>;
  cashout: AsyncState<CashoutDetail>;
};

export const riderCashInitialState: RiderCashState = {
  held: idle(),
  account: idle(),
  statement: idle(),
  cashouts: idle(),
  cashout: idle(),
};
