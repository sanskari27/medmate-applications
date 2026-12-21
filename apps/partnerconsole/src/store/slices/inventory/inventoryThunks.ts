import { createAsyncThunk, type ActionReducerMapBuilder } from "@reduxjs/toolkit";
import type { InventoryList } from "@/libs/utils/inventoryUtils/model";
import {
  beginList,
  beginTask,
  fail,
  rejectedText,
  succeed,
  succeedTask,
} from "@/libs/types/asyncState";
import { problemMessage } from "@/libs/utils/problemMessage";
import {
  clearOnlinePrice,
  listInventory,
  setHsn,
  setInventoryLocation,
  setOnlinePrice,
  setReorderLevel,
  setOnlineSellable,
  setSellLoose,
  type InventoryQuery,
} from "@/services/inventory";
import { attempt } from "@/store/attempt";
import type { InventoryState } from "./inventorySlice";

type Kit = {
  getState: () => unknown;
  rejectWithValue: (message: string) => unknown;
};

async function reload(thunkApi: Kit, fallback: string, write: () => Promise<unknown>) {
  try {
    await write();
  } catch (error) {
    return thunkApi.rejectWithValue(
      problemMessage(error, fallback),
    ) as unknown as InventoryList | null;
  }
  const query = (thunkApi.getState() as unknown as { inventory: InventoryState }).inventory
    .listQuery;
  if (!query) return null;
  try {
    return await listInventory(query);
  } catch {
    return null;
  }
}

export const loadInventory = createAsyncThunk<
  InventoryList,
  InventoryQuery | void,
  { rejectValue: string }
>("inventory/load", (query, thunkApi) =>
  attempt(
    () => listInventory(query ?? undefined),
    "Could not load inventory",
    thunkApi.rejectWithValue,
  ),
);

export const searchInventory = createAsyncThunk<
  InventoryList,
  InventoryQuery,
  { rejectValue: string }
>("inventory/search", (query, thunkApi) =>
  attempt(() => listInventory(query), "Could not load inventory", thunkApi.rejectWithValue),
);

/** Lookup that must not replace the list on screen. */
export const findInventory = createAsyncThunk<
  InventoryList,
  InventoryQuery,
  { rejectValue: string }
>("inventory/find", (query, thunkApi) =>
  attempt(() => listInventory(query), "Could not load inventory", thunkApi.rejectWithValue),
);

export const saveLocation = createAsyncThunk<
  InventoryList | null,
  { productId: string; rack?: string; rackAlt?: string },
  { rejectValue: string }
>("inventory/location", (input, thunkApi) =>
  reload(thunkApi, "Could not set the location", () =>
    setInventoryLocation(input.productId, { rack: input.rack, rackAlt: input.rackAlt }),
  ),
);

export const saveSellLoose = createAsyncThunk<
  InventoryList | null,
  { productId: string; sellLoose: boolean },
  { rejectValue: string }
>("inventory/sellLoose", (input, thunkApi) =>
  reload(thunkApi, "Could not update sell loose", () =>
    setSellLoose(input.productId, input.sellLoose),
  ),
);

export const saveOnlineSellable = createAsyncThunk<
  InventoryList | null,
  { productId: string; onlineSellable: boolean },
  { rejectValue: string }
>("inventory/onlineSellable", (input, thunkApi) =>
  reload(thunkApi, "Could not update online sellable", () =>
    setOnlineSellable(input.productId, input.onlineSellable),
  ),
);

export const saveHsn = createAsyncThunk<
  InventoryList | null,
  { productId: string; hsn: string },
  { rejectValue: string }
>("inventory/hsn", (input, thunkApi) =>
  reload(thunkApi, "Could not save the HSN", () => setHsn(input.productId, input.hsn)),
);

export const saveReorder = createAsyncThunk<
  InventoryList | null,
  { productId: string; reorderLevel: number },
  { rejectValue: string }
>("inventory/reorder", (input, thunkApi) =>
  reload(thunkApi, "Could not save the reorder level", () =>
    setReorderLevel(input.productId, input.reorderLevel),
  ),
);

export const saveOnlinePrice = createAsyncThunk<
  InventoryList | null,
  { productId: string; onlineMrp: string; onlinePrice: string },
  { rejectValue: string }
>("inventory/onlinePrice", (input, thunkApi) =>
  reload(thunkApi, "Could not save the online price", () =>
    setOnlinePrice(input.productId, input.onlineMrp, input.onlinePrice),
  ),
);

export const clearPrice = createAsyncThunk<InventoryList | null, string, { rejectValue: string }>(
  "inventory/clearPrice",
  (productId, thunkApi) =>
    reload(thunkApi, "Could not save the online price", () => clearOnlinePrice(productId)),
);

export function bindInventory(builder: ActionReducerMapBuilder<InventoryState>) {
  builder
    .addCase(loadInventory.pending, (state, action) => {
      state.listQuery = action.meta.arg ? action.meta.arg : null;
      beginList(state.list);
    })
    .addCase(loadInventory.fulfilled, (state, action) => {
      succeed(state.list, action.payload);
    })
    .addCase(loadInventory.rejected, (state, action) => {
      fail(state.list, rejectedText(action.payload, "Could not load inventory"));
    })
    .addCase(searchInventory.pending, (state) => {
      beginList(state.search);
    })
    .addCase(searchInventory.fulfilled, (state, action) => {
      succeed(state.search, action.payload);
    })
    .addCase(searchInventory.rejected, (state, action) => {
      fail(state.search, rejectedText(action.payload, "Could not load inventory"));
    })
    .addCase(saveLocation.pending, (state) => beginTask(state.location))
    .addCase(saveLocation.fulfilled, (state, action) => {
      succeedTask(state.location);
      if (action.payload) succeed(state.list, action.payload);
    })
    .addCase(saveLocation.rejected, (state, action) => {
      fail(state.location, rejectedText(action.payload, "Could not set the location"));
    })
    .addCase(saveSellLoose.pending, (state) => beginTask(state.loose))
    .addCase(saveSellLoose.fulfilled, (state, action) => {
      succeedTask(state.loose);
      if (action.payload) succeed(state.list, action.payload);
    })
    .addCase(saveSellLoose.rejected, (state, action) => {
      fail(state.loose, rejectedText(action.payload, "Could not update sell loose"));
    })
    .addCase(saveOnlineSellable.pending, (state) => beginTask(state.onlineSellable))
    .addCase(saveOnlineSellable.fulfilled, (state, action) => {
      succeedTask(state.onlineSellable);
      if (action.payload) succeed(state.list, action.payload);
    })
    .addCase(saveOnlineSellable.rejected, (state, action) => {
      fail(state.onlineSellable, rejectedText(action.payload, "Could not update online sellable"));
    })
    .addCase(saveHsn.pending, (state) => beginTask(state.hsn))
    .addCase(saveHsn.fulfilled, (state, action) => {
      succeedTask(state.hsn);
      if (action.payload) succeed(state.list, action.payload);
    })
    .addCase(saveHsn.rejected, (state, action) => {
      fail(state.hsn, rejectedText(action.payload, "Could not save the HSN"));
    })
    .addCase(saveReorder.pending, (state) => beginTask(state.reorder))
    .addCase(saveReorder.fulfilled, (state, action) => {
      succeedTask(state.reorder);
      if (action.payload) succeed(state.list, action.payload);
    })
    .addCase(saveReorder.rejected, (state, action) => {
      fail(state.reorder, rejectedText(action.payload, "Could not save the reorder level"));
    })
    .addCase(saveOnlinePrice.pending, (state) => beginTask(state.price))
    .addCase(saveOnlinePrice.fulfilled, (state, action) => {
      succeedTask(state.price);
      if (action.payload) succeed(state.list, action.payload);
    })
    .addCase(saveOnlinePrice.rejected, (state, action) => {
      fail(state.price, rejectedText(action.payload, "Could not save the online price"));
    })
    .addCase(clearPrice.pending, (state) => beginTask(state.price))
    .addCase(clearPrice.fulfilled, (state, action) => {
      succeedTask(state.price);
      if (action.payload) succeed(state.list, action.payload);
    })
    .addCase(clearPrice.rejected, (state, action) => {
      fail(state.price, rejectedText(action.payload, "Could not save the online price"));
    });
}
