import { createSlice } from "@reduxjs/toolkit";
import type { AdjustmentPage, InventoryList } from "@/libs/utils/inventoryUtils/model";
import { idle, type AsyncState } from "@/libs/types/asyncState";
import type { InventoryQuery } from "@/services/inventory";
import { bindInventory } from "./inventoryThunks";

export type InventoryState = {
  list: AsyncState<InventoryList>;
  listQuery: InventoryQuery | null;
  search: AsyncState<InventoryList>;
  location: AsyncState<null>;
  hsn: AsyncState<null>;
  reorder: AsyncState<null>;
  price: AsyncState<null>;
  loose: AsyncState<null>;
  onlineSellable: AsyncState<null>;
  adjust: AsyncState<null>;
  /** Idempotency keys of adjustments that are not known to be saved, by their content. */
  unsent: Record<string, string>;
  adjustments: AsyncState<AdjustmentPage>;
};

const initialState: InventoryState = {
  list: idle(),
  listQuery: null,
  search: idle(),
  location: idle(),
  hsn: idle(),
  reorder: idle(),
  price: idle(),
  loose: idle(),
  onlineSellable: idle(),
  adjust: idle(),
  unsent: {},
  adjustments: idle(),
};

const slice = createSlice({
  name: "inventory",
  initialState,
  reducers: {},
  extraReducers: (builder) => bindInventory(builder),
});

export const inventoryReducer = slice.reducer;
