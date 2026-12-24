import { useState } from "react";
import { AmountInput, Box, Button, Field, Heading, Input, Select, Stack, Text } from "@medmate/ui";
import { cn } from "@/libs/utils/className";
import {
  discountLabel,
  inr2,
  lineReturnReason,
  RETURN_LINE_REASONS,
  taxableOf,
  type PurchaseDocument,
  type PurchaseLine,
} from "@/libs/utils/purchasesUtils/model";

const headCell =
  "sticky top-0 z-20 border-b border-line bg-wash-2 px-2 py-1.5 text-left text-xs font-bold tracking-[0.04em] whitespace-nowrap text-muted uppercase";
const bodyCell = "border-b border-line px-2 py-1 align-middle text-13 text-ink-2";
const footCell = "border-t-2 border-line-2 bg-wash-2 px-2 py-1.5 text-13 font-extrabold text-ink-2";

const columns: { label: string; align: "left" | "right" }[] = [
  { label: "Medicine", align: "left" },
  { label: "Batch", align: "left" },
  { label: "Expiry", align: "left" },
  { label: "Purchased", align: "right" },
  { label: "Free", align: "right" },
  { label: "Returned", align: "right" },
  { label: "On hand", align: "right" },
  { label: "Rate", align: "right" },
  { label: "Disc", align: "right" },
  { label: "MRP", align: "right" },
  { label: "GST", align: "right" },
  { label: "Return qty", align: "right" },
  { label: "Return free", align: "right" },
  { label: "Amount", align: "right" },
];

export function ReturnDialog({
  document,
  saving,
  error,
  onClose,
  onReturn,
}: {
  document: PurchaseDocument;
  saving: boolean;
  error: string | null;
  onClose: () => void;
  onReturn: (
    payload: {
      reason: string;
      lines: { position: number; qty: number; freeQty: number; reason?: string }[];
    },
    key: string,
  ) => void;
}) {
  // One key for this dialog, so a retry after a lost answer cannot save the return twice.
  const [key] = useState(() => crypto.randomUUID());
  const [qty, setQty] = useState<Record<number, string>>({});
  const [free, setFree] = useState<Record<number, string>>({});
  const [reason, setReason] = useState("");
  const [lineReason, setLineReason] = useState<Record<number, string>>({});
  const draft = review(document.lines, qty, free);
  const headerReason = reason.trim();

  return (
    <Box
      className="fixed inset-0 z-[80] flex items-center justify-center bg-[rgba(13,32,21,0.5)] p-4 backdrop-blur-[3px]"
      onClick={onClose}
    >
      <Box
        role="dialog"
        aria-modal="true"
        aria-label="Create return"
        className="flex max-h-[min(880px,calc(100vh-2rem))] w-full max-w-[1200px] flex-col overflow-hidden rounded-lg bg-paper shadow-pop"
        onClick={(event) => event.stopPropagation()}
      >
        <Stack
          direction="row"
          align="center"
          justify="between"
          gap={3}
          className="border-b border-line px-4 py-2.5"
        >
          <Box className="min-w-0">
            <Heading level={3}>Create return</Heading>
            <Text variant="caption">
              {document.id} · {document.distributorName}
            </Text>
          </Box>
          <Button type="button" variant="ghost" size="sm" aria-label="Close" onClick={onClose}>
            Close
          </Button>
        </Stack>
        <Box className="shrink-0 border-b border-line px-4 py-2">
          <Box className="grid gap-2 md:grid-cols-3">
            <Field label="Distributor / supplier">
              <Input
                aria-label="Distributor"
                readOnly
                value={document.distributorName}
                className="bg-wash-2"
              />
            </Field>
            <Field label="Invoice number">
              <Input
                aria-label="Invoice number"
                readOnly
                value={document.invoiceNo}
                className="bg-wash-2"
              />
            </Field>
            <Field label="Invoice date">
              <Input
                aria-label="Invoice date"
                type="date"
                readOnly
                value={document.invoiceDate}
                className="bg-wash-2"
              />
            </Field>
            <Field label="Return reason" className="md:col-span-3">
              <Input
                aria-label="Return reason"
                maxLength={240}
                value={reason}
                onChange={(event) => setReason(event.target.value)}
              />
            </Field>
          </Box>
        </Box>
        <Box className="flex min-h-0 flex-1 flex-col">
          <Stack
            direction="row"
            align="center"
            justify="between"
            gap={2}
            className="shrink-0 px-4 pt-2 pb-1.5"
          >
            <Heading level={4} className="text-sm">
              Items on this bill
            </Heading>
            <Text variant="caption">
              Enter return qty and free. They cannot exceed what is still on this bill and in stock
            </Text>
          </Stack>
          <Box className="min-h-0 flex-1 overflow-auto px-4 pb-2">
            <Box className="rounded-md border border-line bg-paper shadow-sm">
              <table className="w-full min-w-[1100px] border-separate border-spacing-0 text-13 [&_tbody_tr:last-child_td]:border-b-0">
                <thead>
                  <tr>
                    {columns.map((column) => (
                      <th
                        key={column.label}
                        className={cn(
                          headCell,
                          column.align === "right" && "text-right",
                          column.label === "Medicine" &&
                            "sticky left-0 z-[21] shadow-[2px_0_6px_rgba(13,32,21,0.08)]",
                          column.label === "Return qty" && "sticky right-[10.5rem] z-[21]",
                          column.label === "Return free" && "sticky right-[5.25rem] z-[21]",
                          column.label === "Amount" && "sticky right-0 z-[21]",
                        )}
                      >
                        {column.label}
                      </th>
                    ))}
                  </tr>
                </thead>
                <tbody>
                  {document.lines.map((line) => {
                    const row = draft.rows[line.position];
                    const billed = row ? row.qty : 0;
                    const asked = draft.lines.find((item) => item.position === line.position);
                    const returning = Boolean(row?.ok && asked && asked.qty + asked.freeQty > 0);
                    return (
                      <tr key={line.position} className="group hover:bg-wash-2">
                        <td
                          className={cn(
                            bodyCell,
                            "sticky left-0 z-[2] bg-paper font-bold whitespace-nowrap text-ink shadow-[2px_0_6px_rgba(13,32,21,0.08)] group-hover:bg-wash-2",
                          )}
                        >
                          <Stack gap={1}>
                            <Text as="span" className="font-bold">
                              {line.name}
                            </Text>
                            <Select
                              aria-label={`Return reason ${line.name}`}
                              className="h-8 min-w-[140px] text-xs"
                              disabled={!returning}
                              value={lineReason[line.position] ?? ""}
                              onChange={(event) =>
                                setLineReason({
                                  ...lineReason,
                                  [line.position]: event.target.value,
                                })
                              }
                            >
                              <option value="">Header reason</option>
                              {RETURN_LINE_REASONS.map((label) => (
                                <option key={label} value={label}>
                                  {label}
                                </option>
                              ))}
                            </Select>
                          </Stack>
                        </td>
                        <td className={cn(bodyCell, "whitespace-nowrap")}>{line.batchNo}</td>
                        <td className={cn(bodyCell, "whitespace-nowrap")}>{line.expiry}</td>
                        <td className={cn(bodyCell, "text-right tabular-nums")}>{line.qty}</td>
                        <td className={cn(bodyCell, "text-right tabular-nums")}>{line.freeQty}</td>
                        <td className={cn(bodyCell, "text-right whitespace-nowrap tabular-nums")}>
                          {returnedLabel(line)}
                        </td>
                        <td className={cn(bodyCell, "text-right tabular-nums")}>{line.onHand}</td>
                        <td className={cn(bodyCell, "text-right whitespace-nowrap tabular-nums")}>
                          {inr2(line.rate)}
                        </td>
                        <td className={cn(bodyCell, "text-right tabular-nums")}>
                          {discountLabel(line.discount)}
                        </td>
                        <td className={cn(bodyCell, "text-right whitespace-nowrap tabular-nums")}>
                          {inr2(line.mrp)}
                        </td>
                        <td className={cn(bodyCell, "text-right tabular-nums")}>{line.gst}%</td>
                        <td
                          className={cn(
                            bodyCell,
                            "sticky right-[10.5rem] z-[2] w-[96px] bg-paper group-hover:bg-wash-2",
                          )}
                        >
                          <AmountInput
                            aria-label={`Return billed ${line.name}`}
                            aria-invalid={row ? !row.ok : undefined}
                            controlSize="sm"
                            inputMode="numeric"
                            className="text-right"
                            disabled={line.qty - line.returnedQty <= 0 || line.onHand <= 0}
                            value={qty[line.position] ?? ""}
                            onChange={(event) =>
                              setQty({ ...qty, [line.position]: event.target.value })
                            }
                          />
                        </td>
                        <td
                          className={cn(
                            bodyCell,
                            "sticky right-[5.25rem] z-[2] w-[96px] bg-paper group-hover:bg-wash-2",
                          )}
                        >
                          <AmountInput
                            aria-label={`Return free ${line.name}`}
                            aria-invalid={row ? !row.ok : undefined}
                            controlSize="sm"
                            inputMode="numeric"
                            className="text-right"
                            disabled={line.freeQty - line.returnedFree <= 0 || line.onHand <= 0}
                            value={free[line.position] ?? ""}
                            onChange={(event) =>
                              setFree({ ...free, [line.position]: event.target.value })
                            }
                          />
                        </td>
                        <td
                          className={cn(
                            bodyCell,
                            "sticky right-0 z-[2] bg-paper text-right font-bold whitespace-nowrap tabular-nums group-hover:bg-wash-2",
                          )}
                        >
                          {inr2(lineAmount(line, billed))}
                        </td>
                      </tr>
                    );
                  })}
                </tbody>
                <tfoot>
                  <tr>
                    <td colSpan={11} className={footCell}>
                      Return total
                    </td>
                    <td
                      className={cn(
                        footCell,
                        "sticky right-[10.5rem] z-[3] text-right tabular-nums",
                      )}
                    >
                      {draft.billed}
                    </td>
                    <td
                      className={cn(
                        footCell,
                        "sticky right-[5.25rem] z-[3] text-right tabular-nums",
                      )}
                    >
                      {draft.free}
                    </td>
                    <td className={cn(footCell, "sticky right-0 z-[3] text-right tabular-nums")}>
                      {inr2(draft.amount)}
                    </td>
                  </tr>
                </tfoot>
              </table>
            </Box>
          </Box>
        </Box>
        {error ? <Text className="shrink-0 px-4 text-13 font-bold text-rose">{error}</Text> : null}
        {!draft.valid && draft.touched ? (
          <Text className="shrink-0 px-4 text-13 font-bold text-rose">
            Return is more than the quantity received or the stock on hand.
          </Text>
        ) : null}
        <Stack
          direction="row"
          align="center"
          justify="end"
          gap={3}
          wrap
          className="shrink-0 border-t border-line px-4 py-2"
        >
          <Text as="span" className="text-13 text-muted">
            {draft.billed + draft.free} units
          </Text>
          <Text as="span" className="text-base font-bold text-dark">
            Return {inr2(draft.amount)}
          </Text>
          <Button type="button" variant="ghost" onClick={onClose}>
            Cancel
          </Button>
          <Button
            type="button"
            disabled={!headerReason || !draft.anyUnit || !draft.valid || saving}
            onClick={() =>
              onReturn(
                {
                  reason: headerReason,
                  lines: draft.lines
                    .filter((line) => line.qty + line.freeQty > 0)
                    .map((line) => ({
                      position: line.position,
                      qty: line.qty,
                      freeQty: line.freeQty,
                      ...(lineReturnReason(headerReason, lineReason[line.position])
                        ? { reason: lineReturnReason(headerReason, lineReason[line.position]) }
                        : {}),
                    })),
                },
                key,
              )
            }
          >
            Save return
          </Button>
        </Stack>
      </Box>
    </Box>
  );
}

function returnedLabel(line: PurchaseLine): string {
  if (line.returnedFree > 0) return `${line.returnedQty} + ${line.returnedFree} free`;
  return String(line.returnedQty);
}

function lineAmount(line: PurchaseLine, billed: number): number {
  const rate = Number(line.rate);
  if (!Number.isFinite(rate) || billed <= 0) return 0;
  return taxableOf(rate, billed, line.discount) * (1 + line.gst / 100);
}

function whole(value: string): number | null {
  const text = value.trim();
  if (text === "") return 0;
  if (!/^\d+$/.test(text)) return null;
  return Number(text);
}

function review(
  lines: PurchaseLine[],
  qty: Record<number, string>,
  free: Record<number, string>,
): {
  rows: Record<number, { qty: number; ok: boolean }>;
  lines: { position: number; qty: number; freeQty: number }[];
  billed: number;
  free: number;
  amount: number;
  valid: boolean;
  anyUnit: boolean;
  touched: boolean;
} {
  const handUsed = new Map<string, number>();
  const rows: Record<number, { qty: number; ok: boolean }> = {};
  const parsed: { position: number; qty: number; freeQty: number }[] = [];
  let billed = 0;
  let freeUnits = 0;
  let amount = 0;
  let valid = true;
  let anyUnit = false;
  let touched = false;
  for (const line of lines) {
    const qtyText = qty[line.position] ?? "";
    const freeText = free[line.position] ?? "";
    if (qtyText.trim() !== "" || freeText.trim() !== "") touched = true;
    const billedQty = whole(qtyText);
    const freeQty = whole(freeText);
    const key = `${line.productId}\n${line.batchNo}`;
    const used = handUsed.get(key) ?? 0;
    const numeric = billedQty != null && freeQty != null;
    const units = numeric ? billedQty + freeQty : 0;
    const ok =
      numeric &&
      billedQty <= line.qty - line.returnedQty &&
      freeQty <= line.freeQty - line.returnedFree &&
      used + units <= line.onHand;
    if (numeric) handUsed.set(key, used + units);
    const counted = ok ? billedQty : 0;
    rows[line.position] = { qty: counted, ok };
    parsed.push({
      position: line.position,
      qty: numeric ? billedQty : 0,
      freeQty: numeric ? freeQty : 0,
    });
    if (!ok) valid = false;
    if (ok && units > 0) anyUnit = true;
    if (ok) {
      billed += billedQty;
      freeUnits += freeQty;
      amount += lineAmount(line, billedQty);
    }
  }
  return {
    rows,
    lines: parsed,
    billed,
    free: freeUnits,
    amount,
    valid,
    anyUnit,
    touched,
  };
}
