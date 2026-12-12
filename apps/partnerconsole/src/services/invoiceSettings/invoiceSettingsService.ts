import type {
  InvoiceSaveResult,
  InvoiceSettingsView,
} from "@/libs/utils/invoiceSettingsUtils/model";
import { pharmacyEndpoints, request } from "@/services/http";

export function readInvoiceSettings() {
  return request<InvoiceSettingsView>(pharmacyEndpoints.invoiceSettings);
}

export function updateInvoiceSettings(body: FormData) {
  return request<InvoiceSaveResult>(pharmacyEndpoints.invoiceSettings, { method: "POST", body });
}
