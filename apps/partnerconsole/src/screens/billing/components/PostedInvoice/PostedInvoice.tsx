import { IconX } from "@/components/atoms/Icon";
import { InvoicePaper, type InvoiceSale } from "@/components/organisms/InvoicePaper";
import type { PostedBill } from "@/libs/utils/billingUtils/posted";
import type { InvoiceSettingsView } from "@/libs/utils/invoiceSettingsUtils/model";
import { Box, Button, Stack, Text } from "@medmate/ui";
import { useEffect } from "react";

export function PostedInvoice({
  posted,
  settings,
  onNew,
}: {
  posted: PostedBill;
  settings: InvoiceSettingsView | null;
  onNew: () => void;
}) {
  const sale: InvoiceSale = {
    number: posted.number,
    soldAt: Date.parse(posted.soldAt),
    patientName: posted.patientName,
    patientPhone: posted.patientPhone,
    prescribedBy: posted.prescribedBy,
    tender: posted.tender,
    billedBy: posted.billedBy,
    buyerGstin: posted.buyerGstin,
    interstate: posted.interstate,
    billDiscount: Number(posted.extraAmount ?? 0),
    lines: posted.lines.map((line) => ({
      name: line.name,
      hsn: line.hsn ?? "",
      batchNo: line.batchNo,
      expiry: line.expiry,
      qty: line.qty,
      looseQty: line.looseQty,
      loosePrice: line.looseUnitPrice == null ? undefined : Number(line.looseUnitPrice),
      looseMrp:
        line.looseQty && line.looseUnitPrice
          ? roundLooseMrp(Number(line.mrp), Number(line.unitPrice), Number(line.looseUnitPrice))
          : undefined,
      mrp: Number(line.mrp),
      price: Number(line.unitPrice),
      gst: line.gst,
    })),
  };
  useEffect(() => {
    function onKey(event: globalThis.KeyboardEvent) {
      if (event.key !== "Escape") return;
      event.preventDefault();
      onNew();
    }
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, [onNew]);

  const sheet = settings
    ? {
        template: settings.template,
        accent: settings.accent,
        title: settings.title,
        prefix: settings.prefix,
        signatory: settings.signatory,
        bankLine: settings.bankLine,
        showBank: settings.showBank,
        terms: settings.terms,
        showLogo: settings.showLogo && Boolean(settings.logo),
        showStamp: settings.showStamp && Boolean(settings.signature),
        logoUrl: settings.logo?.url ?? null,
        stampUrl: settings.signature?.url ?? null,
        pharmacy: settings.pharmacy,
        bill: sale,
      }
    : null;

  return (
    <Box
      role="dialog"
      aria-modal="true"
      aria-label={posted.tender === "udhaar" ? `Invoice ${posted.number} · on khata` : "Invoice"}
      data-posted-bill=""
      className="fixed inset-0 z-50 flex items-center justify-center bg-ink/45 p-4"
    >
      <Box className="flex max-h-[92vh] w-full max-w-[46rem] flex-col overflow-hidden rounded-lg bg-paper shadow-pop">
        <Stack
          direction="row"
          align="center"
          justify="between"
          className="shrink-0 border-b border-line bg-dark px-3 py-1.5 text-white print:hidden"
        >
          <Text as="span" className="text-13 font-bold text-white">
            {posted.tender === "udhaar"
              ? `Invoice ${posted.number} · on khata`
              : `Invoice ${posted.number}`}
          </Text>
          <Stack direction="row" gap={2}>
            <Button type="button" variant="secondary" onClick={() => window.print()}>
              Print
            </Button>
            <Button type="button" variant="primary" onClick={onNew}>
              New bill
            </Button>
            <Button
              type="button"
              variant="ghost"
              size="sm"
              aria-label="Close"
              className="grid h-8 w-8 place-items-center p-0"
              onClick={onNew}
            >
              <IconX size={18} />
            </Button>
          </Stack>
        </Stack>
        <Box className="min-h-0 flex-1 overflow-auto bg-canvas p-2">
          {sheet ? (
            sheet.template === "thermal" ? (
              <InvoicePaper {...sheet} className="print-area mx-auto" />
            ) : (
              <Box className="invoice-a4-frame">
                <InvoicePaper {...sheet} className="invoice-dialog-fit print-area !min-h-0" />
              </Box>
            )
          ) : (
            <Text as="span" className="font-bold">
              {posted.number}
            </Text>
          )}
        </Box>
      </Box>
    </Box>
  );
}

function roundLooseMrp(mrp: number, unit: number, loose: number) {
  if (!(unit > 0)) return loose;
  return Math.round(((mrp * loose) / unit) * 100) / 100;
}
