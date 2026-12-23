import {
  AmountInput,
  Box,
  Button,
  FitText,
  Heading,
  Input,
  Label,
  PhoneInput,
  Select,
  Stack,
  Text,
} from "@medmate/ui";

import type { DiscountKind } from "@/libs/utils/billingUtils/model";
import { cn } from "@/libs/utils/className";
import { displayPhone } from "@/libs/utils/phoneUtils";
import type { CounterCustomer, Tender } from "@/services/billing";
import type { ReactNode } from "react";
import { Link } from "react-router-dom";
import { rupee, type BillTotals } from "../../billingView";

export function BillingSettlement({
  patientName,
  patientPhone,
  prescribedBy,
  prescriptionNumber,
  needsRx,
  discountType,
  discountValue,
  discountFault,
  discountError,
  cashReceived,
  totals,
  change,
  balance,
  chargeAllowed,
  ready,
  chargeHint,
  charging,
  error,
  walkIn = false,
  onWalkIn,
  onPatient,
  onPrescription,
  onDiscountType,
  onDiscountValue,
  onCash,
  onCharge,
  tender,
  onTender,
  cost = false,
  interstate = false,
  hideDiscount = false,
  purchaseSummary = false,
  hospitals = [],
  hospitalId = "",
  onHospital,
  customer = null,
}: {
  patientName: string;
  patientPhone: string;
  prescribedBy: string;
  prescriptionNumber: string;
  needsRx: boolean;
  discountType: DiscountKind;
  discountValue: number;
  discountFault?: { source: string; tick: number } | null;
  discountError?: string | null;
  cashReceived: string;
  totals: BillTotals;
  change: number;
  balance: number;
  chargeAllowed: boolean;
  ready: boolean;
  chargeHint: string | null;
  charging: boolean;
  error: string | null;
  walkIn?: boolean;
  onWalkIn?: (walkIn: boolean) => void;
  onPatient: (name: string, phone: string) => void;
  onPrescription: (doctor: string, number: string) => void;
  onDiscountType: (type: DiscountKind) => void;
  onDiscountValue: (value: number) => void;
  onCash: (value: string) => void;
  onCharge: () => void;
  tender: Tender;
  onTender: (tender: Tender) => void;
  cost?: boolean;
  interstate?: boolean;
  hideDiscount?: boolean;
  purchaseSummary?: boolean;
  hospitals: { id: string; name: string; phone: string }[];
  hospitalId: string;
  onHospital: (id: string) => void;
  customer?: CounterCustomer | null;
}) {
  return (
    <Box className="shrink-0 rounded-md border border-line bg-paper p-3 shadow-sm">
      <Box className="grid items-start gap-4 lg:grid-cols-12">
        <Box className="grid min-w-0 gap-2 border-line sm:grid-cols-2 lg:col-span-4 lg:border-r lg:pr-4">
          <Heading level={3} className="sm:col-span-2 text-sm font-extrabold text-mid">
            {cost ? "Hospital" : "Customer"}
          </Heading>
          {cost ? null : (
            <Stack direction="row" gap={1} className="rounded-sm bg-canvas p-1 sm:col-span-2">
              <PayOption
                name="party"
                label="Walk In"
                selected={walkIn}
                onSelect={() => onWalkIn?.(true)}
              />
              <PayOption
                name="party"
                label="Details"
                selected={!walkIn}
                onSelect={() => onWalkIn?.(false)}
              />
            </Stack>
          )}
          {cost ? (
            <Field id="hospital-account" label="Account" className="sm:col-span-2 min-w-0">
              <Select
                id="hospital-account"
                aria-label="Hospital"
                value={hospitalId}
                onChange={(event) => onHospital(event.target.value)}
                className="h-8 w-full min-w-0 py-0 text-13"
              >
                <option value="">Choose a hospital</option>
                {hospitals.map((hospital) => (
                  <option key={hospital.id} value={hospital.id}>
                    {hospital.name} · {displayPhone(hospital.phone)}
                  </option>
                ))}
              </Select>
            </Field>
          ) : walkIn ? (
            <Text as="span" className="text-13 text-muted sm:col-span-2">
              Walk - In · 9999999999
            </Text>
          ) : (
            <>
              <Field id="patient-phone" label="Phone">
                <PhoneInput
                  id="patient-phone"
                  value={patientPhone}
                  onChange={(digits) => onPatient(patientName, digits)}
                  controlSize="sm"
                />
              </Field>
              <Field id="patient-name" label="Customer name">
                <Input
                  id="patient-name"
                  value={patientName}
                  placeholder="Walk-in customer"
                  onChange={(event) => onPatient(event.target.value, patientPhone)}
                  controlSize="sm"
                />
              </Field>
            </>
          )}
          {cost || walkIn ? null : (
            <Text as="span" className="text-13 text-muted sm:col-span-2">
              {patientPhone.length}/10 digits
              {patientName.trim() ? ` · ${patientName.trim()}` : " · Name required"}
              {customer?.known && customer.name ? ` · Known customer` : null}
              {customer && !customer.known ? " · New customer" : null}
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
          )}
          {cost || !customer ? null : (
            <Text as="span" className="text-13 text-muted sm:col-span-2">
              Credit limit {rupee(Number(customer.creditLimit))} · Outstanding{" "}
              {rupee(Number(customer.outstanding))}
            </Text>
          )}
          {needsRx ? (
            <>
              <Field id="prescribed-by" label={cost ? "Prescribed by" : "Prescribed by *"}>
                <Input
                  id="prescribed-by"
                  required={!cost}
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
            <Text as="span" className="text-13 text-muted sm:col-span-2">
              No prescription on this bill
            </Text>
          )}
        </Box>

        <Box className="grid min-w-0 content-start gap-2 border-line lg:col-span-4 lg:border-r lg:pr-4">
          <Heading level={3} className="text-sm font-extrabold text-mid">
            Settlement
          </Heading>
          {cost ? (
            <Text as="span" className="text-13 text-muted">
              Added to this hospital&apos;s outstanding. Settle it from Hospitals.
            </Text>
          ) : (
            <Stack direction="row" gap={1} className="rounded-sm bg-canvas p-1">
              <PayOption
                label="Cash"
                selected={tender === "cash"}
                onSelect={() => onTender("cash")}
              />
              <PayOption label="UPI" selected={tender === "upi"} onSelect={() => onTender("upi")} />
              <PayOption
                label="Card"
                selected={tender === "card"}
                onSelect={() => onTender("card")}
              />
              <PayOption
                label="Udhaar"
                selected={tender === "udhaar"}
                disabled={walkIn}
                onSelect={() => onTender("udhaar")}
              />
            </Stack>
          )}
          {cost ? null : (
            <>
              <Text as="span" className="text-13 text-muted">
                {walkIn
                  ? "Walk-in bills must be paid in full."
                  : tender === "udhaar"
                    ? "On the customer's khata. Settled later."
                    : balance > 0 && cashReceived.trim() !== ""
                      ? "Balance due goes to this customer's udhaar."
                      : tender === "cash"
                        ? "Cash is collected at the counter."
                        : "Collected with the tender chosen for this bill."}
              </Text>
            </>
          )}
          <Box className="grid grid-cols-2 gap-2">
            {hideDiscount ? null : (
              <>
                <Field id="bill-extra" label="Bill discount">
                  <Select
                    id="bill-extra"
                    aria-label="Extra discount"
                    value={discountType}
                    onChange={(event) => onDiscountType(event.target.value as DiscountKind)}
                    aria-invalid={discountFault ? true : undefined}
                    shakeOnError={discountFault ? discountFault.tick : false}
                    className="h-8 py-0 text-13"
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
                    error={discountFault ? (discountError ?? undefined) : undefined}
                  >
                    <AmountInput
                      id="bill-extra-value"
                      value={discountValue}
                      onChange={(event) => onDiscountValue(Number(event.target.value))}
                      shakeOnError={discountFault ? discountFault.tick : false}
                      controlSize="sm"
                    />
                  </Field>
                )}
              </>
            )}
            {cost ? null : (
              <>
                <Field id="cash-received" label="Amount Received">
                  <AmountInput
                    id="cash-received"
                    value={cashReceived}
                    placeholder="0.00"
                    onChange={(event) => onCash(event.target.value.replace(/[^\d.]/g, ""))}
                    controlSize="sm"
                  />
                </Field>
                <Readout label="Change to return" value={rupee(change)} strong />
                <Readout label="Balance due" value={rupee(balance)} />
                <Readout label="Tender" value={tenderLabel(tender)} />
              </>
            )}
          </Box>
        </Box>

        <Box className="min-w-0 rounded-sm bg-canvas px-3 py-2.5 lg:col-span-4">
          <Box className="mb-2 flex items-center justify-between gap-2">
            <Heading level={3} className="text-sm font-extrabold text-mid">
              Bill summary
            </Heading>
            <Text as="span" className="text-xs text-muted tabular-nums">
              {totals.lines} items · {totals.units} units
            </Text>
          </Box>
          <Box className="grid grid-cols-2 gap-x-3 gap-y-0.5">
            <Money
              label={purchaseSummary ? "Purchase value" : "Gross MRP"}
              value={totals.subtotal}
            />
            {cost ? null : <Money label="Offer discount" value={totals.offers} signed />}
            {hideDiscount ? null : <Money label="Row special" value={totals.lineExtra} signed />}
            {hideDiscount ? null : <Money label="Bill discount" value={totals.billOff} signed />}
            {hideDiscount ? null : <Money label="Total discount" value={totals.savings} signed />}
            <Money label="Taxable value" value={totals.taxable} muted />
            {interstate ? (
              <Money label="IGST" value={totals.gst} muted />
            ) : (
              <>
                <Money label="CGST" value={totals.cgst} muted />
                <Money label="SGST" value={totals.sgst} muted />
              </>
            )}
            <Money label="GST included" value={totals.gst} muted />
            <Money label="You save" value={totals.savings} />
          </Box>
          <Box className="mt-2 flex items-end justify-between gap-2 border-t border-line pt-2">
            <Box className="min-w-0 flex-1">
              <Text
                as="span"
                className="mb-1 block text-xs font-bold tracking-[0.06em] text-muted uppercase"
              >
                Amount payable
              </Text>
              <FitText className="text-2xl leading-none font-extrabold">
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
                  className="h-auto min-w-[104px] flex-col px-3 py-2.5 text-sm"
                  onClick={onCharge}
                >
                  Charge
                  <Text as="span" aria-hidden className="text-xs font-medium text-mint">
                    Ctrl+Enter
                  </Text>
                </Button>
                {!ready && chargeHint ? (
                  <Text className="max-w-[160px] text-right text-xs text-rose">{chargeHint}</Text>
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
        className={`whitespace-normal text-13 ${muted ? "text-ink-2" : "text-muted"}`}
      >
        {label}
      </Text>
      <FitText className={`text-right text-13 ${signed && value > 0 ? "text-dark" : "text-ink"}`}>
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
      <FitText className={`h-8 text-13 leading-8 ${strong ? "font-bold text-dark" : "text-ink"}`}>
        {value}
      </FitText>
    </Box>
  );
}

function Field({
  id,
  label,
  className,
  error,
  children,
}: {
  id: string;
  label: string;
  className?: string;
  error?: string;
  children: ReactNode;
}) {
  return (
    <Box className={cn("grid min-w-0 gap-1", className)}>
      <Label htmlFor={id} size="sm" className="tracking-[0.06em] text-muted uppercase">
        {label}
      </Label>
      {children}
      {error ? (
        <Text variant="caption" className="text-rose" role="alert">
          {error}
        </Text>
      ) : null}
    </Box>
  );
}

function tenderLabel(tender: Tender) {
  if (tender === "udhaar") return "Udhaar";
  if (tender === "upi") return "UPI";
  if (tender === "card") return "Card";
  return "Cash";
}

function PayOption({
  label,
  selected,
  disabled,
  name = "pay",
  onSelect,
}: {
  label: string;
  selected?: boolean;
  disabled?: boolean;
  name?: string;
  onSelect: () => void;
}) {
  return (
    <label
      className={`flex-1 rounded-sm px-2 py-1.5 text-center text-13 font-semibold ${disabled ? "cursor-not-allowed text-muted opacity-50" : "cursor-pointer"} ${selected ? "bg-dark text-white" : "text-muted"}`}
    >
      <input
        type="radio"
        name={name}
        value={label.toLowerCase()}
        checked={selected === true}
        disabled={disabled}
        aria-label={label}
        onChange={onSelect}
        className="sr-only"
      />
      {label}
    </label>
  );
}
