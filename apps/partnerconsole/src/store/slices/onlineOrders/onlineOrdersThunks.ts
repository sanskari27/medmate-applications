import { createAsyncThunk, type ActionReducerMapBuilder } from "@reduxjs/toolkit";
import type { DecisionBody, OnlineOrder } from "@/libs/utils/onlineOrdersUtils/types";
import {
  beginList,
  beginTask,
  fail,
  idle,
  rejectedText,
  succeed,
  succeedTask,
} from "@/libs/types/asyncState";
import { problemMessage } from "@/libs/utils/problemMessage";
import {
  decideOnlineOrder,
  listOnlineOrders,
  readOnlineOrder,
  type OnlineOrderQuery,
} from "@/services/onlineOrders";
import { attempt } from "@/store/attempt";

export const loadOnlineOrders = createAsyncThunk<
  OnlineOrder[],
  OnlineOrderQuery | undefined,
  { rejectValue: string }
>("onlineOrders/load", (query, thunkApi) =>
  attempt(
    () => listOnlineOrders(query ?? {}),
    "Could not load online orders",
    thunkApi.rejectWithValue,
  ),
);

export const loadOnlineOrder = createAsyncThunk<OnlineOrder, string, { rejectValue: string }>(
  "onlineOrders/read",
  (id, thunkApi) =>
    attempt(
      () => readOnlineOrder(id),
      "Could not load this online order",
      thunkApi.rejectWithValue,
    ),
);

export const decideOrder = createAsyncThunk<
  OnlineOrder,
  { id: string; body: DecisionBody; fallback: string },
  { rejectValue: string }
>("onlineOrders/decide", async (input, thunkApi) => {
  try {
    const order = await decideOnlineOrder(input.id, input.body);
    void thunkApi.dispatch(loadOnlineOrders());
    return order;
  } catch (error) {
    return thunkApi.rejectWithValue(
      problemMessage(error, input.fallback),
    ) as unknown as OnlineOrder;
  }
});

export function bindOnlineOrders(
  builder: ActionReducerMapBuilder<import("./onlineOrdersSlice").OnlineOrdersState>,
) {
  builder
    .addCase(loadOnlineOrders.pending, (state) => beginList(state.list))
    .addCase(loadOnlineOrders.fulfilled, (state, action) => succeed(state.list, action.payload))
    .addCase(loadOnlineOrders.rejected, (state, action) => {
      fail(state.list, rejectedText(action.payload, "Could not load online orders"));
    })
    .addCase(loadOnlineOrder.pending, (state, action) => {
      if (state.detailId !== action.meta.arg) state.detail = idle();
      state.detailId = action.meta.arg;
      beginList(state.detail);
    })
    .addCase(loadOnlineOrder.fulfilled, (state, action) => succeed(state.detail, action.payload))
    .addCase(loadOnlineOrder.rejected, (state, action) => {
      fail(state.detail, rejectedText(action.payload, "Could not load this online order"));
    })
    .addCase(decideOrder.pending, (state) => beginTask(state.save))
    .addCase(decideOrder.fulfilled, (state, action) => {
      succeedTask(state.save);
      succeed(state.detail, action.payload);
    })
    .addCase(decideOrder.rejected, (state, action) => {
      fail(state.save, rejectedText(action.payload, "Could not update this order"));
    });
}
