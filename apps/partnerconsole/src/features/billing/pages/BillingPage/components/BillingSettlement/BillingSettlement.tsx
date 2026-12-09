import { Box } from "@/components/ui/Box";
import { Button } from "@/components/ui/Button";
import { FitText } from "@/components/ui/FitText";
import { Heading } from "@/components/ui/Heading";
import { Input } from "@/components/ui/Input";
import { Label } from "@/components/ui/Label";
import { Select } from "@/components/ui/Select";
import { Stack } from "@/components/ui/Stack";
import { Text } from "@/components/ui/Text";
import type { ReactNode } from "react";
import { Link } from "react-router-dom";
import type { DiscountKind } from "../../../../model";
import { rupee, type BillTotals } from "../../billingView";

export function BillingSettlement({
  patientName,
  patientPhone,
  prescribedBy,
  prescriptionNumber,
  needsRx,
  discountType,
  discountValue,
  cashReceived,
  totals,
  change,
  balance,
  chargeAllowed,
  ready,
  chargeHint,
  charging,
  error,
  onPatient,
  onPrescription,
  onDiscountType,
  onDiscountValue,
  onCash,
  onCharge,
  payMode,
  onPayMode,
}: {
  patientName: string;
  patientPhone: string;
  prescribedBy: string;
  prescriptionNumber: string;
  needsRx: boolean;
  discountType: DiscountKind;
  discountValue: number;
  cashReceived: string;
  totals: BillTotals;
  change: number;
  balance: number;
  chargeAllowed: boolean;
  ready: boolean;
  chargeHint: string | null;
  charging: boolean;
  error: string | null;
  onPatient: (name: string, phone: string) => void;
  onPrescription: (doctor: string, number: string) => void;
  onDiscountType: (type: DiscountKind) => void;
  onDiscountValue: (value: number) => void;
  onCash: (value: string) => void;
  onCharge: () => void;
  payMode: "cash" | "credit";
  onPayMode: (mode: "cash" | "credit") => void;
}) {
  return (
    <Box className="shrink-0 rounded-md border border-line bg-paper p-3 shadow-sm">
      <Box className="grid items-start gap-4 lg:grid-cols-12">
        <Box className="grid min-w-0 gap-2 border-line sm:grid-cols-2 lg:col-span-4 lg:border-r lg:pr-4">
          <Heading level={3} className="sm:col-span-2 text-[13.5px] font-extrabold text-mid">
            Customer
          </Heading>
          <Field id="patient-phone" label="Phone">
            <Input
              id="patient-phone"
              inputMode="numeric"
              value={patientPhone}
              placeholder="10 digits"
              onChange={(event) =>
                onPatient(patientName, event.target.value.replace(/\D/g, "").slice(0, 10))
              }
              controlSize="sm"
            />
          </Field>
          <Field id="patient-name" label="Patient name">
            <Input
              id="patient-name"
              value={patientName}
              placeholder="Walk-in customer"
              onChange={(event) => onPatient(event.target.value, patientPhone)}
              controlSize="sm"
            />
          </Field>
          <Text as="span" className="text-[12.5px] text-muted sm:col-span-2">
            {patientPhone.length}/10 digits
            {patientName.trim() ? ` · ${patientName.trim()}` : " · Name required"}
            {patientPhone.length === 10 ? (
              <>
                {" · "}
                <Link
                  to={`/sales?q=${encodeURIComponent(patientPhone)}`}
                  className="font-bold text-dark"
                >
                  Find this phone in sales
                </Link>
              </>
            ) : null}
          </Text>
          {needsRx ? (
            <>
              <Field id="prescribed-by" label="Prescribed by">
                <Input
                  id="prescribed-by"
                  value={prescribedBy}
                  onChange={(event) => onPrescription(event.target.value, prescriptionNumber)}
                  controlSize="sm"
                />
              </Field>
              <Field id="prescription-number" label="Prescription number">
                <Input
                  id="prescription-number"
                  value={prescriptionNumber}
                  onChange={(event) => onPrescription(prescribedBy, event.target.value)}
                  controlSize="sm"
                />
              </Field>
            </>
          ) : (
            <Text as="span" className="text-[12.5px] text-muted sm:col-span-2">
              No prescription on this bill
            </Text>
          )}
        </Box>

        <Box className="grid min-w-0 content-start gap-2 border-line lg:col-span-4 lg:border-r lg:pr-4">
          <Heading level={3} className="text-[13.5px] font-extrabold text-mid">
            Settlement
          </Heading>
          <Stack direction="row" gap={1} className="rounded-sm bg-canvas p-1">
            <PayOption
              label="Cash"
              selected={payMode === "cash"}
              onSelect={() => onPayMode("cash")}
            />
            <PayOption
              label="UPI"
              title="UPI payment is not available on counter billing yet"
              aria-label="UPI — not available yet"
            />
            <PayOption
              label="Card"
              title="Card payment is not available on counter billing yet"
              aria-label="Card — not available yet"
            />
            <PayOption
              label="Credit"
              selected={payMode === "credit"}
              onSelect={() => onPayMode("credit")}
            />
          </Stack>
          <Text as="span" className="text-[12.5px] text-muted">
            {payMode === "credit"
              ? "On the customer's khata. Settled later."
              : "Cash is collected at the counter. UPI and card are not taken on this bill."}
          </Text>
          <Box className="grid grid-cols-2 gap-2">
            <Field id="bill-extra" label="Bill discount">
              <Select
                id="bill-extra"
                aria-label="Extra discount"
                value={discountType}
                onChange={(event) => onDiscountType(event.target.value as DiscountKind)}
                className="h-8 py-0 text-[13px]"
              >
                <option value="none">None</option>
                <option value="percent">Percent off the bill</option>
                <option value="flat">Rupees off the bill</option>
              </Select>
            </Field>
            {discountType === "none" ? (
              <Readout label="Discount amount" value={rupee(0)} />
            ) : (
              <Field
                id="bill-extra-value"
                label={discountType === "percent" ? "Percent" : "Rupees"}
              >
                <Input
                  id="bill-extra-value"
                  inputMode="decimal"
                  value={discountValue}
                  onChange={(event) => onDiscountValue(Number(event.target.value))}
                  controlSize="sm"
                />
              </Field>
            )}
            <Field id="cash-received" label="Cash received">
              <Input
                id="cash-received"
                inputMode="decimal"
                value={cashReceived}
                placeholder="0.00"
                onChange={(event) => onCash(event.target.value.replace(/[^\d.]/g, ""))}
                controlSize="sm"
              />
            </Field>
            <Readout label="Change to return" value={rupee(change)} strong />
            <Readout label="Balance due" value={rupee(balance)} />
            <Readout label="Pay mode" value={payMode === "credit" ? "Credit" : "Cash"} />
          </Box>
        </Box>

        <Box className="min-w-0 rounded-sm bg-canvas px-3 py-2.5 lg:col-span-4">
          <Box className="mb-2 flex items-center justify-between gap-2">
            <Heading level={3} className="text-[13.5px] font-extrabold text-mid">
              Bill summary
            </Heading>
            <Text as="span" className="font-display text-[12px] text-muted tabular-nums">
              {totals.lines} items · {totals.units} units
            </Text>
          </Box>
          <Box className="grid grid-cols-2 gap-x-3 gap-y-0.5">
            <Money label="Gross MRP" value={totals.subtotal} />
            <Money label="Offer discount" value={totals.offers} signed />
            <Money label="Row special" value={totals.lineExtra} signed />
            <Money label="Bill discount" value={totals.billOff} signed />
            <Money label="Total discount" value={totals.savings} signed />
            <Money label="Taxable value" value={totals.taxable} muted />
            <Money label="CGST" value={totals.cgst} muted />
            <Money label="SGST" value={totals.sgst} muted />
            <Money label="GST included" value={totals.gst} muted />
            <Money label="You save" value={totals.savings} />
          </Box>
          <Box className="mt-2 flex items-end justify-between gap-2 border-t border-line pt-2">
            <Box className="min-w-0 flex-1">
              <Text
                as="span"
                className="mb-1 block text-[11px] font-bold tracking-[0.06em] text-muted uppercase"
              >
                Amount payable
              </Text>
              <FitText className="text-[22px] leading-none font-extrabold">
                {rupee(totals.payable)}
              </FitText>
            </Box>
            {chargeAllowed ? (
              <Stack className="items-end gap-1">
                <Button
                  type="button"
                  variant="primary"
                  size="lg"
                  aria-label="Charge"
                  disabled={!ready || charging}
                  className="h-auto min-w-[104px] flex-col px-3 py-2.5 text-[13.5px]"
                  onClick={onCharge}
                >
                  Charge
                  <Text as="span" aria-hidden className="text-[11px] font-medium text-mint">
                    Ctrl+Enter
                  </Text>
                </Button>
                {!ready && chargeHint ? (
                  <Text className="max-w-[160px] text-right text-[12px] text-rose">
                    {chargeHint}
                  </Text>
                ) : null}
              </Stack>
            ) : null}
          </Box>
        </Box>
      </Box>
      {error ? (
        <Text variant="caption" className="mt-2 text-rose" role="alert">
          {error}
        </Text>
      ) : null}
    </Box>
  );
}

function Money({
  label,
  value,
  signed,
  muted,
}: {
  label: string;
  value: number;
  signed?: boolean;
  muted?: boolean;
}) {
  const text = signed && value > 0 ? `-${rupee(value)}` : rupee(value);
  return (
    <Box className="grid min-w-0 grid-cols-[minmax(0,1fr)_minmax(0,1.3fr)] items-baseline gap-2 py-0.5">
      <Text
        as="span"
        title={label}
        className={`whitespace-normal text-[12.5px] ${muted ? "text-ink-2" : "text-muted"}`}
      >
        {label}
      </Text>
      <FitText
        className={`text-right text-[12.5px] ${signed && value > 0 ? "text-dark" : "text-ink"}`}
      >
        {text}
      </FitText>
    </Box>
  );
}

function Readout({ label, value, strong }: { label: string; value: string; strong?: boolean }) {
  return (
    <Box className="grid min-w-0 gap-1">
      <Label size="sm" className="tracking-[0.06em] text-muted uppercase">
        {label}
      </Label>
      <FitText
        className={`h-8 text-[13px] leading-8 ${strong ? "font-bold text-dark" : "text-ink"}`}
      >
        {value}
      </FitText>
    </Box>
  );
}

function Field({ id, label, children }: { id: string; label: string; children: ReactNode }) {
  return (
    <Box className="grid min-w-0 gap-1">
      <Label htmlFor={id} size="sm" className="tracking-[0.06em] text-muted uppercase">
        {label}
      </Label>
      {children}
    </Box>
  );
}

function PayOption({
  label,
  selected,
  onSelect,
  // title,
  "aria-label": ariaLabel,
}: {
  label: string;
  selected?: boolean;
  onSelect?: () => void;
  title?: string;
  "aria-label"?: string;
}) {
  const enabled = Boolean(onSelect);
  return (
    <label
      className={`flex-1 rounded-sm px-2 py-1.5 text-center text-[13px] font-semibold ${selected ? "bg-dark text-white" : "text-muted"} ${enabled ? "cursor-pointer" : ""}`}
    >
      <input
        type="radio"
        name="pay"
        value={label.toLowerCase()}
        checked={selected === true}
        disabled={!enabled}
        aria-label={ariaLabel ?? label}
        onChange={() => onSelect?.()}
        className="sr-only"
      />
      {label}
    </label>
  );
}
