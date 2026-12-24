import { createSlice } from "@reduxjs/toolkit";
import { bindAsync } from "@/store/bindAsync";
import { payoutsInitialState } from "./payoutsTypes";
import {
  fetchDue,
  fetchOrderPayout,
  fetchPayment,
  fetchPayments,
  fetchShop,
  fetchShopOrders,
  fetchStatement,
} from "./payoutsThunks";

const payoutsSlice = createSlice({
  name: "payouts",
  initialState: payoutsInitialState,
  reducers: {},
  extraReducers: (builder) => {
    bindAsync(builder, fetchDue, (state) => state.due, "Could not load payouts");
    bindAsync(builder, fetchPayments, (state) => state.payments, "Could not load payments");
    bindAsync(builder, fetchPayment, (state) => state.payment, "Could not open this payment");
    bindAsync(
      builder,
      fetchShop,
      (state) => state.shop,
      "Could not open the payouts of this pharmacy",
    );
    bindAsync(builder, fetchShopOrders, (state) => state.orders, "Could not load the orders");
    bindAsync(builder, fetchOrderPayout, (state) => state.order, "Could not open this order");
    bindAsync(builder, fetchStatement, (state) => state.statement, "Could not load the statement");
  },
});

export const payoutsReducer = payoutsSlice.reducer;
