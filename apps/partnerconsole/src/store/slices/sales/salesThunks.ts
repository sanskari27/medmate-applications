import { createAsyncThunk, type ActionReducerMapBuilder } from "@reduxjs/toolkit";
import type { SaleList, SaleOne } from "@/libs/utils/salesUtils/model";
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
import { createSaleReturn, listSales, readSale, type SaleQuery } from "@/services/sales";
import { attempt } from "@/store/attempt";
import type { SalesState } from "./salesSlice";

type Kit = { getState: () => unknown; rejectWithValue: (message: string) => unknown };

async function reload(thunkApi: Kit) {
  const query = (thunkApi.getState() as { sales: SalesState }).sales.query ?? { page: 1, size: 25 };
  try {
    return await listSales(query);
  } catch {
    return null;
  }
}

export const loadSales = createAsyncThunk<SaleList, SaleQuery | void, { rejectValue: string }>(
  "sales/load",
  (query, thunkApi) =>
    attempt(
      () => listSales(query ?? { page: 1, size: 25 }),
      "Could not load sales",
      thunkApi.rejectWithValue,
    ),
);

export const readSaleDetail = createAsyncThunk<SaleOne, string, { rejectValue: string }>(
  "sales/read",
  (id, thunkApi) => attempt(() => readSale(id), "Could not load sales", thunkApi.rejectWithValue),
);

export const createSaleReturnRequest = createAsyncThunk<
  SaleList | null,
  { id: string; body: unknown },
  { rejectValue: string }
>("sales/return", async (input, thunkApi) => {
  try {
    await createSaleReturn(input.id, input.body);
  } catch (error) {
    return thunkApi.rejectWithValue(
      problemMessage(error, "Could not save this return"),
    ) as unknown as SaleList | null;
  }
  const id = (thunkApi.getState() as { sales: SalesState }).sales.detailId;
  if (id) void thunkApi.dispatch(readSaleDetail(id));
  return reload(thunkApi);
});

export function bindSales(builder: ActionReducerMapBuilder<SalesState>) {
  builder
    .addCase(loadSales.pending, (state, action) => {
      state.query = action.meta.arg ?? { page: 1, size: 25 };
      beginList(state.list);
    })
    .addCase(loadSales.fulfilled, (state, action) => succeed(state.list, action.payload))
    .addCase(loadSales.rejected, (state, action) => {
      fail(state.list, rejectedText(action.payload, "Could not load sales"));
    })
    .addCase(readSaleDetail.pending, (state, action) => {
      if (state.detailId !== action.meta.arg) state.detail = idle();
      state.detailId = action.meta.arg;
      beginList(state.detail);
    })
    .addCase(readSaleDetail.fulfilled, (state, action) => succeed(state.detail, action.payload))
    .addCase(readSaleDetail.rejected, (state, action) => {
      fail(state.detail, rejectedText(action.payload, "Could not load sales"));
    })
    .addCase(createSaleReturnRequest.pending, (state) => beginTask(state.save))
    .addCase(createSaleReturnRequest.fulfilled, (state, action) => {
      succeedTask(state.save);
      if (action.payload) succeed(state.list, action.payload);
    })
    .addCase(createSaleReturnRequest.rejected, (state, action) => {
      fail(state.save, rejectedText(action.payload, "Could not save this return"));
    });
}
