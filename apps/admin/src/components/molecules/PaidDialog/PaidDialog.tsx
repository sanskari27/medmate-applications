import { useState } from "react";
import { AmountInput, Field, Input } from "@medmate/ui";
import { ActionDialog } from "@/components/molecules/ActionDialog";
import { Notice } from "@/components/molecules/Notice";
import { isoToKolkataInput } from "@/libs/utils/dateUtils";

/** 12 PAY-4 and 13 CSH-7: what the bank shows, so that a wrong transfer is seen here. */
export function PaidDialog({
  what,
  to,
  newBank = null,
  busy,
  error,
  onClose,
  onConfirm,
}: {
  /** Only for a payment the amount is typed again, because it is a sum of many orders. */
  what: "payment" | "cash-out";
  /** The receiver and its masked account, because two payments can have the same amount. */
  to: string;
  /** What to do when the bank details changed since, or null. */
  newBank?: string | null;
  busy: boolean;
  error: string | null;
  onClose: () => void;
  onConfirm: (body: { amount: string; reference: string; paidOn: string }) => void;
}) {
  const [amount, setAmount] = useState("");
  const [reference, setReference] = useState("");
  const [today] = useState(() => isoToKolkataInput(new Date().toISOString()).slice(0, 10));
  const [paidOn, setPaidOn] = useState(today);
  return (
    <ActionDialog
      title={`Mark this ${what} as paid?`}
      confirm="Mark as paid"
      busy={busy}
      error={error}
      onClose={onClose}
      onConfirm={() => onConfirm({ amount: amount.trim(), reference: reference.trim(), paidOn })}
    >
      <p className="m-0">
        {what === "payment" ? "Payment" : "Cash-out"} to <b>{to}</b>.
      </p>
      {newBank ? <Notice tone="bad">{newBank}</Notice> : null}
      <p className="m-0">
        Continue only when the bank shows the transfer as done. Type everything as it stands in the
        statement of the bank.
      </p>
      {what === "payment" ? (
        <Field label="Amount that left the bank" htmlFor="paid-amount">
          <AmountInput
            id="paid-amount"
            autoComplete="off"
            value={amount}
            onChange={(event) => setAmount(event.target.value)}
          />
        </Field>
      ) : null}
      <Field
        label="Reference of the bank"
        htmlFor="paid-reference"
        hint="For example the UTR. Each transfer has its own."
      >
        <Input
          id="paid-reference"
          autoComplete="off"
          maxLength={100}
          value={reference}
          onChange={(event) => setReference(event.target.value)}
        />
      </Field>
      <Field label="Day of the transfer" htmlFor="paid-day">
        <Input
          id="paid-day"
          type="date"
          max={today}
          value={paidOn}
          onChange={(event) => setPaidOn(event.target.value)}
        />
      </Field>
    </ActionDialog>
  );
}
