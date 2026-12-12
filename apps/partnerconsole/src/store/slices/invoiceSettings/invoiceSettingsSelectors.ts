import type { InvoiceSettingsState } from "./invoiceSettingsSlice";
export const selectInvoiceSettings = (state: { invoiceSettings: InvoiceSettingsState }) =>
  state.invoiceSettings.settings;
export const selectInvoiceSettingsSave = (state: { invoiceSettings: InvoiceSettingsState }) =>
  state.invoiceSettings.save;
