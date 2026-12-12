import { createSlice } from "@reduxjs/toolkit";
import type { InvoiceSettingsView } from "@/libs/utils/invoiceSettingsUtils/model";
import { idle, type AsyncState } from "@/libs/types/asyncState";
import { bindInvoiceSettings } from "./invoiceSettingsThunks";

export type InvoiceSettingsState = {
  settings: AsyncState<InvoiceSettingsView>;
  save: AsyncState<null>;
};
const initialState: InvoiceSettingsState = { settings: idle(), save: idle() };
const slice = createSlice({
  name: "invoiceSettings",
  initialState,
  reducers: {},
  extraReducers: (builder) => bindInvoiceSettings(builder),
});
export const invoiceSettingsReducer = slice.reducer;
