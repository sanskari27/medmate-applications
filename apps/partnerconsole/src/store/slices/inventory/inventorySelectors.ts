import type { InventoryState } from "./inventorySlice";

export const selectInventory = (state: { inventory: InventoryState }) => state.inventory.list;
export const selectInventoryAdjust = (state: { inventory: InventoryState }) =>
  state.inventory.adjust;
export const selectAdjustments = (state: { inventory: InventoryState }) =>
  state.inventory.adjustments;
export const selectInventorySearch = (state: { inventory: InventoryState }) =>
  state.inventory.search;
export const selectInventoryLocation = (state: { inventory: InventoryState }) =>
  state.inventory.location;
export const selectInventoryHsn = (state: { inventory: InventoryState }) => state.inventory.hsn;
export const selectInventoryReorder = (state: { inventory: InventoryState }) =>
  state.inventory.reorder;
export const selectInventoryPrice = (state: { inventory: InventoryState }) => state.inventory.price;
export const selectInventoryLoose = (state: { inventory: InventoryState }) => state.inventory.loose;
export const selectInventoryOnlineSellable = (state: { inventory: InventoryState }) =>
  state.inventory.onlineSellable;
