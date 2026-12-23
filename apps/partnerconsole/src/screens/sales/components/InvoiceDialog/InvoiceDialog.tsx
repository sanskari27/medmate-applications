import { useEffect } from "react";
import { Link } from "react-router-dom";
import { InvoicePaper, type InvoiceSale } from "@/components/organisms/InvoicePaper";
import { onlineAdjustments } from "@/libs/utils/invoiceSettingsUtils/invoice";
import type { InvoiceSettingsView } from "@/libs/utils/invoiceSettingsUtils/model";
import { Box, Button, Stack, Text } from "@medmate/ui";
import type { SaleDocument } from "@/libs/utils/salesUtils/model";

export function InvoiceDialog({
  sale,
  settings,
  canReturn,
  onClose,
  onReturn,
}: {
  sale: SaleDocument;
  settings: InvoiceSettingsView | null;
  canReturn: boolean;
  onClose: () => void;
  onReturn: () => void;
}) {
  const paper = toPaper(sale);
  const remaining = sale.lines.some(
    (line) =>
      line.qty - (line.returnedQty ?? 0) > 0 ||
      (line.looseQty ?? 0) - (line.returnedLooseQty ?? 0) > 0,
  );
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
        bill: paper,
      }
    : null;
  useEffect(() => {
    function onKey(event: globalThis.KeyboardEvent) {
      if (event.key !== "Escape") return;
      event.preventDefault();
      onClose();
    }
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, [onClose]);

  return (
    <Box
      role="dialog"
      aria-modal="true"
      aria-label="Invoice"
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
            Invoice {sale.number}
          </Text>
          <Stack direction="row" gap={2}>
            {canReturn && remaining ? (
              <Button type="button" variant="secondary" onClick={onReturn}>
                Return
              </Button>
            ) : null}
            <Button type="button" variant="secondary" onClick={() => window.print()}>
              Print
            </Button>
            <Button type="button" variant="primary" onClick={onClose}>
              Close
            </Button>
          </Stack>
        </Stack>
        <Stack
          direction="row"
          wrap
          className="gap-1.5 border-b border-line px-3 py-1.5 print:hidden"
        >
          {sale.lines.map((line) => (
            <Button key={line.position} variant="link" asChild>
              <Link to={`/inventory?q=${encodeURIComponent(line.productId || line.name)}`}>
                {line.name}
              </Link>
            </Button>
          ))}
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
              {sale.number}
            </Text>
          )}
        </Box>
      </Box>
    </Box>
  );
}

function billAdjustments(
  sale: SaleDocument,
): Pick<InvoiceSale, "billDiscount" | "charges" | "payable"> {
  if (sale.channel === "online" && sale.payable != null) {
    const adjustments = onlineAdjustments(sale.subtotal, sale.discount, sale.payable);
    return {
      billDiscount: adjustments.discount,
      charges: adjustments.charges,
      payable: adjustments.payable,
    };
  }
  return { billDiscount: Number(sale.extraAmount ?? 0), charges: 0 };
}

function toPaper(sale: SaleDocument): InvoiceSale {
  return {
    number: sale.number,
    soldAt: Date.parse(sale.soldAt),
    patientName: sale.patientName,
    patientPhone: sale.patientPhone,
    prescribedBy: sale.prescribedBy,
    tender: sale.tender,
    billedBy: sale.billedBy,
    buyerGstin: sale.buyerGstin,
    interstate: sale.interstate,
    ...billAdjustments(sale),
    lines: sale.lines.map((line) => ({
      name: line.name,
      hsn: line.hsn ?? "",
      batchNo: line.batchNo,
      expiry: line.expiry,
      qty: line.qty,
      looseQty: line.looseQty,
      loosePrice: line.looseUnitPrice == null ? undefined : Number(line.looseUnitPrice),
      looseMrp:
        line.looseQty && line.looseUnitPrice
          ? roundLooseMrp(
              Number(line.mrp ?? 0),
              Number(line.unitPrice ?? 0),
              Number(line.looseUnitPrice),
            )
          : undefined,
      mrp: Number(line.mrp ?? 0),
      price: Number(line.unitPrice ?? 0),
      gst: line.gst ?? 0,
    })),
  };
}

function roundLooseMrp(mrp: number, unit: number, loose: number) {
  if (!(unit > 0)) return loose;
  return Math.round(((mrp * loose) / unit) * 100) / 100;
}
