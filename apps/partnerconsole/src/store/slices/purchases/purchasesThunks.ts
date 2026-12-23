import { createAsyncThunk, type ActionReducerMapBuilder } from "@reduxjs/toolkit";
import type {
  MedicineHit,
  MedicineSnapshot,
  PurchaseList,
  PurchaseOne,
} from "@/libs/utils/purchasesUtils/model";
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
  createPurchase,
  createPurchaseReturn as postPurchaseReturn,
  listPurchases,
  readPurchase,
  searchMedicines,
  validateMedicines,
  type PurchaseQuery,
} from "@/services/purchases";
import { attempt } from "@/store/attempt";
import type { PurchasesState } from "./purchasesSlice";

type Kit = { getState: () => unknown; rejectWithValue: (message: string) => unknown };

async function reload(thunkApi: Kit, fallback: string, write: () => Promise<unknown>) {
  try {
    await write();
  } catch (error) {
    return thunkApi.rejectWithValue(
      problemMessage(error, fallback),
    ) as unknown as PurchaseList | null;
  }
  const query = (thunkApi.getState() as unknown as { purchases: PurchasesState }).purchases.query;
  if (!query) return null;
  try {
    return await listPurchases(query);
  } catch {
    return null;
  }
}

export const loadPurchases = createAsyncThunk<PurchaseList, PurchaseQuery, { rejectValue: string }>(
  "purchases/load",
  (query, thunkApi) =>
    attempt(() => listPurchases(query), "Could not load purchases", thunkApi.rejectWithValue),
);

export const readPurchaseDetail = createAsyncThunk<PurchaseOne, string, { rejectValue: string }>(
  "purchases/read",
  (id, thunkApi) =>
    attempt(() => readPurchase(id), "Could not load purchases", thunkApi.rejectWithValue),
);

export const createPurchaseRequest = createAsyncThunk<
  PurchaseList | null,
  unknown,
  { rejectValue: string }
>("purchases/create", (body, thunkApi) =>
  reload(thunkApi, "Could not save this purchase", () => createPurchase(body)),
);

export const createPurchaseReturn = createAsyncThunk<
  PurchaseList | null,
  { id: string; body: unknown; key: string },
  { rejectValue: string }
>("purchases/return", (input, thunkApi) =>
  reload(thunkApi, "Could not save this return", () =>
    postPurchaseReturn(input.id, input.body, input.key),
  ),
);

export const searchMedicinesRequest = createAsyncThunk<
  { medicines: MedicineHit[] },
  string,
  { rejectValue: string }
>("purchases/search", (q, thunkApi) =>
  attempt(
    () => searchMedicines(q, thunkApi.signal),
    "Could not search medicines",
    thunkApi.rejectWithValue,
  ),
);

export const validateMedicinesRequest = createAsyncThunk<
  { products: MedicineSnapshot[]; missing: string[]; ambiguous: string[] },
  { ids: string[] },
  { rejectValue: string }
>("purchases/validate", (body, thunkApi) =>
  attempt(
    () => validateMedicines(body.ids),
    "Could not check these products",
    thunkApi.rejectWithValue,
  ),
);

export function bindPurchases(builder: ActionReducerMapBuilder<PurchasesState>) {
  builder
    .addCase(loadPurchases.pending, (state, action) => {
      state.query = action.meta.arg;
      beginList(state.list);
    })
    .addCase(loadPurchases.fulfilled, (state, action) => succeed(state.list, action.payload))
    .addCase(loadPurchases.rejected, (state, action) => {
      fail(state.list, rejectedText(action.payload, "Could not load purchases"));
    })
    .addCase(readPurchaseDetail.pending, (state, action) => {
      if (state.detailId !== action.meta.arg) state.detail = idle();
      state.detailId = action.meta.arg;
      beginList(state.detail);
    })
    .addCase(readPurchaseDetail.fulfilled, (state, action) => succeed(state.detail, action.payload))
    .addCase(readPurchaseDetail.rejected, (state, action) => {
      fail(state.detail, rejectedText(action.payload, "Could not load purchases"));
    })
    .addCase(createPurchaseRequest.pending, (state) => beginTask(state.save))
    .addCase(createPurchaseReturn.pending, (state) => beginTask(state.save))
    .addCase(createPurchaseRequest.fulfilled, (state, action) => {
      succeedTask(state.save);
      if (action.payload) succeed(state.list, action.payload);
    })
    .addCase(createPurchaseReturn.fulfilled, (state, action) => {
      succeedTask(state.save);
      if (action.payload) succeed(state.list, action.payload);
    })
    .addCase(createPurchaseRequest.rejected, (state, action) => {
      fail(state.save, rejectedText(action.payload, "Could not save this purchase"));
    })
    .addCase(createPurchaseReturn.rejected, (state, action) => {
      fail(state.save, rejectedText(action.payload, "Could not save this return"));
    });
}
