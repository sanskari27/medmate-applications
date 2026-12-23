import { useEffect } from "react";
import { Box, Button, DataTable, Field, Heading, Input, Stack, Text } from "@medmate/ui";
import { InvoicePaper, type InvoiceSale } from "@/components/organisms/InvoicePaper";
import { IconPrint, IconRx, IconX } from "@/components/atoms/Icon";
import { TonePill } from "@/components/molecules/TonePill/TonePill";
import { displayPhone } from "@/libs/utils/phoneUtils";
import { cn } from "@/libs/utils/className";
import { round2 } from "@/libs/utils/invoiceSettingsUtils/invoice";
import type { InvoiceSettingsView } from "@/libs/utils/invoiceSettingsUtils/model";
import {
  formatWhen,
  itemSummary,
  money,
  needsRx,
  paymentLabel,
  shortOrderId,
  showsRider,
  statusLabel,
  statusTone,
  unitCount,
} from "@/libs/utils/onlineOrdersUtils/model";
import { useStoredFile } from "@/libs/utils/storedImage";
import type { OnlineOrder } from "@/libs/utils/onlineOrdersUtils/types";

function StatusPill({ status }: { status: string }) {
  return (
    <Text
      as="span"
      className={cn(
        "inline-flex items-center gap-1 rounded-full px-[9px] py-[3px] text-xs font-bold whitespace-nowrap",
        statusTone(status),
      )}
    >
      <Box className="inline-block h-1.5 w-1.5 shrink-0 rounded-full bg-current" />
      {statusLabel(status)}
    </Text>
  );
}

function toPaper(order: OnlineOrder): InvoiceSale {
  const discount = Number(order.discount);
  const method =
    order.paymentMethod === "COD" || order.paymentMethod === "CASH_ON_DELIVERY"
      ? "cod"
      : order.paymentMethod.toLowerCase();
  return {
    number: shortOrderId(order.id),
    soldAt: Date.parse(order.createdAt),
    patientName: order.address?.receiverName ?? "Customer",
    patientPhone: order.address?.receiverPhone ?? "",
    prescribedBy: null,
    tender: method,
    // Delivery and platform fees are not the pharmacy's sale, so its bill leaves them out.
    billDiscount: discount,
    charges: 0,
    payable: round2(Number(order.merchandise) - discount),
    lines: order.lines.map((line) => ({
      name: line.name,
      hsn: "",
      batchNo: "—",
      expiry: "—",
      qty: line.qty,
      mrp: Number(line.unitPrice || 0),
      price: Number(line.unitPrice || 0),
      gst: 0,
    })),
  };
}

export function OrderDialog({
  order,
  settings,
  tab,
  canDecide,
  saving,
  error,
  reason,
  onReason,
  onTab,
  onClose,
  onAccept,
  onReject,
}: {
  order: OnlineOrder;
  settings: InvoiceSettingsView | null;
  tab: "details" | "invoice";
  canDecide: boolean;
  saving: boolean;
  error: string | null;
  reason: string;
  onReason: (value: string) => void;
  onTab: (tab: "details" | "invoice") => void;
  onClose: () => void;
  onAccept: () => void;
  onReject: () => void;
}) {
  const pending = order.status === "CONFIRMATION_PENDING";
  const phone = order.address?.receiverPhone
    ? displayPhone(order.address.receiverPhone)
    : "Unknown";
  const name = order.address?.receiverName ?? "Unknown customer";
  const address = order.address
    ? [
        order.address.line1,
        order.address.line2,
        order.address.landmark,
        order.address.city,
        order.address.pincode,
      ]
        .filter(Boolean)
        .join(", ")
    : null;
  const paper = toPaper(order);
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
    function onKey(event: KeyboardEvent) {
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
      aria-label={`${shortOrderId(order.id)} online order`}
      className="fixed inset-0 z-50 flex items-center justify-center bg-ink/45 p-4 print:static print:bg-transparent print:p-0"
    >
      <Box className="flex max-h-[92vh] w-full max-w-[46rem] flex-col overflow-hidden rounded-lg bg-paper shadow-pop print:max-h-none print:shadow-none">
        <Stack
          direction="row"
          align="start"
          justify="between"
          className="shrink-0 border-b border-line px-5 py-4 print:hidden"
        >
          <Box>
            <Heading level={3} className="text-base">
              {shortOrderId(order.id)}{" "}
              <Text as="span" className="text-13 font-semibold text-muted">
                · Online order
              </Text>
            </Heading>
            <Stack direction="row" wrap className="mt-1.5 gap-1.5">
              <StatusPill status={order.status} />
              {needsRx(order) ? (
                <Text
                  as="span"
                  className="inline-flex items-center gap-1 rounded-md bg-rose-bg px-[7px] py-[2px] text-[10.5px] font-bold text-rose"
                >
                  <IconRx size={11} /> Prescription
                </Text>
              ) : null}
            </Stack>
          </Box>
          <Button type="button" variant="ghost" size="sm" aria-label="Close" onClick={onClose}>
            <IconX size={18} />
          </Button>
        </Stack>

        <Box className="px-5 pt-3 print:hidden">
          <Stack
            direction="row"
            role="tablist"
            aria-label="Order view"
            className="inline-flex gap-0.5 rounded-[10px] border border-line bg-canvas p-[3px]"
          >
            <Button
              type="button"
              role="tab"
              variant="ghost"
              size="sm"
              aria-selected={tab === "details"}
              className={cn(
                "rounded-[7px] border-transparent shadow-none",
                tab === "details"
                  ? "bg-dark text-white hover:bg-dark hover:text-white"
                  : "bg-transparent text-muted hover:bg-wash hover:text-ink",
              )}
              onClick={() => onTab("details")}
            >
              Details
            </Button>
            <Button
              type="button"
              role="tab"
              variant="ghost"
              size="sm"
              aria-selected={tab === "invoice"}
              className={cn(
                "rounded-[7px] border-transparent shadow-none",
                tab === "invoice"
                  ? "bg-dark text-white hover:bg-dark hover:text-white"
                  : "bg-transparent text-muted hover:bg-wash hover:text-ink",
              )}
              onClick={() => onTab("invoice")}
            >
              Invoice
            </Button>
          </Stack>
        </Box>

        <Box className="min-h-0 flex-1 overflow-auto px-5 py-4">
          {tab === "details" ? (
            <Stack className="gap-4">
              <Box className="grid grid-cols-2 gap-3 sm:grid-cols-3">
                <Fact label="Order date & time" value={formatWhen(order.createdAt)} />
                <Fact label="Amount" value={money(order.payable)} strong />
                <Fact label="Payment" value={paymentLabel(order.paymentMethod)} />
                <Fact label="Customer" value={`${name} · ${phone}`} />
                <Fact
                  label="Items"
                  value={`${unitCount(order)} units · ${order.lines.length} lines`}
                />
                <Fact label="GST" value={money(order.taxTotal)} />
                {showsRider(order.status) ? (
                  <>
                    <Fact label="Rider" value={order.rider?.displayName?.trim() || "—"} />
                    <Fact
                      label="Rider phone"
                      value={order.rider?.phone ? displayPhone(order.rider.phone) : "—"}
                    />
                  </>
                ) : null}
              </Box>
              {address ? <Text className="text-13 text-muted">Deliver to: {address}</Text> : null}
              {order.deliveryInstructions ? (
                <Text className="text-13 text-ink-2">{order.deliveryInstructions}</Text>
              ) : null}
              {needsRx(order) ? (
                <Box>
                  <Text className="mb-2 text-xs font-extrabold tracking-[0.08em] text-faint uppercase">
                    Prescription
                  </Text>
                  <Text className="text-sm text-ink">
                    {order.prescriptionFileName ?? "Prescription attached"}
                  </Text>
                  <Text className="mt-1 text-13 text-muted">{itemSummary(order)}</Text>
                  {Array.from({ length: order.prescriptionPages ?? 0 }, (_, page) => (
                    <PrescriptionPage key={page} orderId={order.id} page={page} />
                  ))}
                </Box>
              ) : null}
              <Box>
                <Text className="mb-2 text-xs font-extrabold tracking-[0.08em] text-faint uppercase">
                  Items
                </Text>
                <DataTable
                  rows={order.lines}
                  rowKey={(line) => `${line.productId}-${line.pharmacyId}`}
                  columns={[
                    {
                      key: "item",
                      header: "Item",
                      render: (line) => (
                        <>
                          <Text className="font-bold text-ink">{line.name}</Text>
                          {line.requiresPrescription ? (
                            <TonePill tone="amber" className="mt-1">
                              Rx required
                            </TonePill>
                          ) : null}
                        </>
                      ),
                    },
                    {
                      key: "qty",
                      header: "Qty",
                      align: "right",
                      cellClassName: "tabular-nums",
                      render: (line) => line.qty,
                    },
                    {
                      key: "rate",
                      header: "Rate",
                      align: "right",
                      cellClassName: "tabular-nums",
                      render: (line) => money(line.unitPrice),
                    },
                    {
                      key: "amount",
                      header: "Amount",
                      align: "right",
                      cellClassName: "font-bold tabular-nums",
                      render: (line) => money(line.lineTotal),
                    },
                  ]}
                />
                <Stack
                  direction="row"
                  justify="between"
                  className="mt-3 text-sm font-extrabold text-dark"
                >
                  <Text as="span">Total payable</Text>
                  <Text as="span" className="tabular-nums">
                    {money(order.payable)}
                  </Text>
                </Stack>
              </Box>
              {order.statusNote ? (
                <Box className="rounded-md border border-line bg-rose-bg/40 px-3.5 py-3">
                  <Text className="text-xs font-bold tracking-[0.06em] text-rose uppercase">
                    Status note
                  </Text>
                  <Text className="mt-1 text-sm text-ink">{order.statusNote}</Text>
                </Box>
              ) : null}
              {pending && canDecide ? (
                <Field label="Rejection reason" htmlFor="online-order-reason">
                  <Input
                    id="online-order-reason"
                    value={reason}
                    onChange={(event) => onReason(event.target.value)}
                    placeholder="Required only when rejecting"
                  />
                </Field>
              ) : null}
              {error ? <Text className="text-13 font-bold text-rose">{error}</Text> : null}
            </Stack>
          ) : sheet ? (
            <Box className="invoice-a4-frame">
              <InvoicePaper {...sheet} className="invoice-dialog-fit print-area !min-h-0" />
            </Box>
          ) : (
            <Text className="text-sm text-muted">Invoice settings are not loaded yet.</Text>
          )}
        </Box>

        <Stack
          direction="row"
          align="center"
          justify="end"
          wrap
          className="shrink-0 gap-2.5 border-t border-line px-5 py-3.5 print:hidden"
        >
          {pending && canDecide ? (
            <Button
              type="button"
              variant="rose"
              onClick={onReject}
              disabled={saving || reason.trim().length === 0}
            >
              Reject order
            </Button>
          ) : null}
          <Button type="button" variant="ghost" onClick={onClose}>
            Close
          </Button>
          {pending && canDecide ? (
            <Button type="button" variant="gold" onClick={onAccept} disabled={saving}>
              Accept order
            </Button>
          ) : null}
          <Button type="button" onClick={() => window.print()}>
            <IconPrint size={16} /> Print / PDF
          </Button>
        </Stack>
      </Box>
    </Box>
  );
}

function PrescriptionPage({ orderId, page }: { orderId: string; page: number }) {
  const file = useStoredFile(`/api/v1/pharmacy/online-orders/${orderId}/prescription/${page}`);
  const label = `Prescription page ${page + 1}`;
  return (
    <Box className="mt-2">
      {file.failed ? (
        <Text className="text-13 font-bold text-rose">Could not open this file</Text>
      ) : !file.src ? (
        <Text className="text-13 text-muted">Opening file</Text>
      ) : file.type.startsWith("image/") ? (
        <img src={file.src} alt={label} className="w-full rounded-md border border-line" />
      ) : (
        <iframe title={label} src={file.src} className="h-[480px] w-full bg-paper" />
      )}
    </Box>
  );
}

function Fact({ label, value, strong }: { label: string; value: string; strong?: boolean }) {
  return (
    <Box>
      <Text className="text-xs text-muted">{label}</Text>
      <Text className={cn("mt-0.5 text-13 text-ink", strong && "font-extrabold")}>{value}</Text>
    </Box>
  );
}
