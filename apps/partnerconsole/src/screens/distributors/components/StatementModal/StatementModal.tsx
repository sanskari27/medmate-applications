import { useState, type ChangeEvent } from "react";
import { Link } from "react-router-dom";
import {
  Box,
  Button,
  CardLine,
  FitText,
  Heading,
  AmountInput,
  Input,
  Label,
  Stack,
  Text,
} from "@medmate/ui";

import { displayPhone } from "@/libs/utils/phoneUtils";
import { kolkataDay } from "@/libs/utils/dateUtils";
import { EXPENSE_PRESETS, expenseRange } from "@/libs/utils/expensesUtils/model";
import {
  DateRangePicker,
  matchDateRange,
} from "@/components/molecules/DateRangePicker/DateRangePicker";
import { PageBar } from "@/components/molecules/PageBar";
import { TonePill, type PillTone } from "@/components/molecules/TonePill/TonePill";
import {
  PAYMENT_MODES,
  inr,
  ledgerTotals,
  statementRows,
  type Distributor,
  type PaymentMode,
  type PaymentPayload,
} from "@/libs/utils/distributorsUtils/model";

const selectClass =
  "w-full rounded-sm border border-line-2 bg-paper px-3 py-[9px] text-sm text-ink outline-none focus:border-mid focus:shadow-focus";

export function StatementModal({
  distributor,
  canPay,
  saving,
  error,
  page = 1,
  size = 25,
  total,
  purchaseTotal,
  paymentTotal,
  returnTotal,
  from = "",
  to = "",
  onRange,
  onPage,
  onClose,
  onPay,
  onReverse,
}: {
  distributor: Distributor;
  canPay: boolean;
  saving: boolean;
  error: string | null;
  page?: number;
  size?: number;
  total?: number;
  purchaseTotal?: number;
  paymentTotal?: number;
  returnTotal?: number;
  from?: string;
  to?: string;
  onRange?: (from: string, to: string) => void;
  onPage?: (page: number) => void;
  onClose: () => void;
  onPay: (payment: PaymentPayload) => void;
  onReverse: (paymentId: string) => void;
}) {
  const [amount, setAmount] = useState("");
  const [mode, setMode] = useState<PaymentMode>("cash");
  const [note, setNote] = useState("");
  const [customRange, setCustomRange] = useState(false);
  const today = kolkataDay();
  const statementChoices = EXPENSE_PRESETS.map((item) =>
    item.key === "custom" ? item : { ...item, ...expenseRange(item.key, today) },
  );
  const statementPeriod = customRange
    ? "custom"
    : !from && !to
      ? "this-month"
      : matchDateRange(from, to, statementChoices);
  const pageTotals = ledgerTotals(distributor);
  const totals = {
    opening: pageTotals.opening,
    purchases: purchaseTotal ?? pageTotals.purchases,
    payments: paymentTotal ?? pageTotals.payments,
    returns: returnTotal ?? pageTotals.returns,
  };
  const rows = statementRows(distributor);
  const [advance, setAdvance] = useState(false);
  const parsed = Number(amount);
  const extra = parsed - Math.max(0, distributor.outstandingRupees);
  const payable = Number.isInteger(parsed) && parsed >= 1 && (extra <= 0 || advance);

  return (
    <Box
      className="fixed inset-0 z-[80] flex items-center justify-center bg-[rgba(13,32,21,0.5)] p-6 backdrop-blur-[3px]"
      onClick={onClose}
    >
      <Box
        role="dialog"
        aria-modal="true"
        aria-label={`${distributor.name} transactions`}
        className="flex max-h-[90vh] w-full max-w-[960px] flex-col overflow-hidden rounded-lg bg-paper shadow-pop"
        onClick={(event) => event.stopPropagation()}
      >
        <Stack
          direction="row"
          align="center"
          justify="between"
          className="border-b border-line px-5 py-4"
        >
          <Box>
            <Heading level={3}>{distributor.name}</Heading>
            <Text className="mt-1 text-13 text-muted">{displayPhone(distributor.phone)}</Text>
          </Box>
          <Button type="button" variant="ghost" size="sm" aria-label="Close" onClick={onClose}>
            Close
          </Button>
        </Stack>
        <Box className="overflow-y-auto px-5 py-4">
          <Box className="mb-4">
            <DateRangePicker
              value={statementPeriod}
              from={from}
              to={to}
              choices={statementChoices}
              onChoice={(next) => {
                if (next === "custom") {
                  setCustomRange(true);
                  return;
                }
                setCustomRange(false);
                if (next === "all") {
                  const range = expenseRange("all", today);
                  onRange?.(range.from, range.to);
                  return;
                }
                const range = expenseRange(next as (typeof EXPENSE_PRESETS)[number]["key"], today);
                onRange?.(range.from, range.to);
              }}
              onFrom={(value) => {
                setCustomRange(true);
                onRange?.(value, to);
              }}
              onTo={(value) => {
                setCustomRange(true);
                onRange?.(from, value);
              }}
            />
          </Box>
          <Box className="mb-4 grid min-w-0 grid-cols-[repeat(auto-fit,minmax(min(100%,140px),1fr))] gap-2.5">
            <Figure label="Opening" value={inr(totals.opening)} />
            <Figure label="Purchases" value={inr(totals.purchases)} />
            <Figure label="Payments" value={inr(totals.payments)} />
            <Figure label="Returns" value={inr(totals.returns)} />
            <Figure
              label="Outstanding"
              value={inr(distributor.outstandingRupees)}
              tone={
                distributor.outstandingRupees > 0
                  ? "text-[#b4232a]"
                  : distributor.outstandingRupees < 0
                    ? "text-green"
                    : "text-dark"
              }
            />
          </Box>
          <Box className="overflow-hidden rounded-md border border-line">
            <Box className="overflow-x-auto">
              <table className="w-full border-separate border-spacing-0 text-13">
                <thead>
                  <tr>
                    {["Date", "Type", "Reference", "Details", "Amount", "Balance"].map(
                      (heading) => (
                        <th
                          key={heading}
                          className="bg-wash-2 px-3.5 py-[11px] text-left text-xs font-bold tracking-[0.07em] text-muted uppercase"
                        >
                          {heading}
                        </th>
                      ),
                    )}
                  </tr>
                </thead>
                <tbody>
                  {rows.map((row) => (
                    <tr key={row.id} className="border-t border-line">
                      <td className="border-t border-line px-3.5 py-3 text-muted">{row.when}</td>
                      <td className="border-t border-line px-3.5 py-3 font-semibold">
                        <TonePill tone={statementTypeTone(row.type)}>{row.type}</TonePill>
                      </td>
                      <td className="border-t border-line px-3.5 py-3 text-xs">
                        {row.href ? (
                          <Button variant="link" asChild>
                            <Link to={row.href}>{row.reference}</Link>
                          </Button>
                        ) : (
                          row.reference
                        )}
                      </td>
                      <td className="border-t border-line px-3.5 py-3 text-muted">
                        {row.details}
                        {canPay && row.reversible ? (
                          <Button
                            type="button"
                            variant="link"
                            className="ml-2"
                            aria-label={`Reverse ${row.id}`}
                            onClick={() => onReverse(row.id)}
                          >
                            Reverse
                          </Button>
                        ) : null}
                      </td>
                      <td
                        className={`border-t border-line px-3.5 py-3 text-right font-bold whitespace-nowrap tabular-nums ${statementAmountTone(row.amount)}`}
                      >
                        {row.amount}
                      </td>
                      <td className="border-t border-line px-3.5 py-3 text-right font-bold whitespace-nowrap tabular-nums">
                        {row.balance}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </Box>
            <PageBar
              page={page}
              size={size}
              total={total ?? distributor.transactions?.length ?? 0}
              onPage={onPage ?? (() => undefined)}
            />
          </Box>
          {canPay ? (
            <Box className="mt-4 border-t border-line pt-4">
              <Heading level={4} className="mb-3 text-13">
                Record payment
              </Heading>
              <Box className="grid gap-3 md:grid-cols-3">
                <AmountInput
                  aria-label="Amount"
                  min={1}
                  placeholder="Amount (₹)"
                  value={amount}
                  onChange={(event) => setAmount(event.target.value)}
                />
                <select
                  aria-label="Payment mode"
                  className={selectClass}
                  value={mode}
                  onChange={(event: ChangeEvent<HTMLSelectElement>) =>
                    setMode(event.target.value as PaymentMode)
                  }
                >
                  {PAYMENT_MODES.map((item) => (
                    <option key={item.value} value={item.value}>
                      {item.label}
                    </option>
                  ))}
                </select>
                <Input
                  aria-label="Note"
                  placeholder="Note"
                  value={note}
                  onChange={(event) => setNote(event.target.value)}
                />
              </Box>
              {extra > 0 ? (
                <Label className="mt-3 flex items-center gap-2">
                  <input
                    type="checkbox"
                    checked={advance}
                    onChange={(event) => setAdvance(event.target.checked)}
                  />
                  Keep {inr(extra)} above the outstanding as advance
                </Label>
              ) : null}
              {error ? <Text className="mt-3 text-13 font-bold text-rose">{error}</Text> : null}
              <Stack direction="row" justify="end" className="mt-3">
                <Button
                  type="button"
                  disabled={!payable || saving}
                  onClick={() =>
                    onPay({
                      amountRupees: parsed,
                      mode,
                      note: note.trim() ? note.trim() : null,
                      ...(extra > 0 ? { advance: true as const } : {}),
                    })
                  }
                >
                  Record payment
                </Button>
              </Stack>
            </Box>
          ) : null}
        </Box>
      </Box>
    </Box>
  );
}

function statementTypeTone(type: string): PillTone {
  if (type === "Purchase bill") return "blue";
  if (type === "Payment") return "green";
  if (type === "Return") return "amber";
  if (type === "Payment reversed") return "rose";
  return "gray";
}

function statementAmountTone(amount: string): string {
  if (amount.startsWith("+")) return "text-rose";
  if (amount.startsWith("−") || amount.startsWith("-")) return "text-green";
  return "";
}

function Figure({
  label,
  value,
  tone = "text-dark",
}: {
  label: string;
  value: string;
  tone?: string;
}) {
  return (
    <Box className="min-w-0 max-w-full overflow-hidden rounded-[10px] border border-line bg-paper px-3.5 py-2">
      <CardLine className="text-13 text-muted">{label}</CardLine>
      <FitText className={`mt-px text-base font-bold ${tone}`}>{value}</FitText>
    </Box>
  );
}
