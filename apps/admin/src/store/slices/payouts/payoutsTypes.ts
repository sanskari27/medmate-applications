import { idle, type AsyncState } from "@/libs/types/asyncState";
import type {
  DuePage,
  OrderPage,
  OrderPayout,
  PaymentDetail,
  PaymentPage,
  ShopDetail,
  Statement,
} from "@/libs/types/payouts";

export type PayoutsState = {
  due: AsyncState<DuePage>;
  payments: AsyncState<PaymentPage>;
  payment: AsyncState<PaymentDetail>;
  shop: AsyncState<ShopDetail>;
  orders: AsyncState<OrderPage>;
  order: AsyncState<OrderPayout>;
  statement: AsyncState<Statement>;
};

export const payoutsInitialState: PayoutsState = {
  due: idle(),
  payments: idle(),
  payment: idle(),
  shop: idle(),
  orders: idle(),
  order: idle(),
  statement: idle(),
};
