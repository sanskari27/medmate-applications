import type {
  InvoiceFile,
  InvoiceSaveResult,
  InvoiceSettingsView,
} from "@/libs/utils/invoiceSettingsUtils/model";
import { pharmacyEndpoints, request } from "@/services/http";

type InvoiceWire<T> = Omit<T, "logo" | "signature"> & {
  logo: InvoiceFile | string | null;
  signature: InvoiceFile | string | null;
};

export async function readInvoiceSettings() {
  return withFiles(
    await request<InvoiceWire<InvoiceSettingsView>>(pharmacyEndpoints.invoiceSettings),
  );
}

export async function updateInvoiceSettings(body: FormData) {
  return withFiles(
    await request<InvoiceWire<InvoiceSaveResult>>(pharmacyEndpoints.invoiceSettings, {
      method: "POST",
      body,
    }),
  );
}

function withFiles<
  T extends { logo: InvoiceFile | string | null; signature: InvoiceFile | string | null },
>(
  view: T,
): Omit<T, "logo" | "signature"> & { logo: InvoiceFile | null; signature: InvoiceFile | null } {
  return { ...view, logo: asFile(view.logo), signature: asFile(view.signature) };
}

function asFile(value: InvoiceFile | string | null | undefined): InvoiceFile | null {
  if (!value) return null;
  if (typeof value === "string") return { contentType: "", url: value };
  return value.url ? value : null;
}
