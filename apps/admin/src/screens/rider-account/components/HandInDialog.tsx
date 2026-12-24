import { useState } from "react";
import { AmountInput, Field, Input, Select } from "@medmate/ui";
import { ActionDialog } from "@/components/molecules/ActionDialog";
import { Notice } from "@/components/molecules/Notice";
import { money } from "@/libs/utils/orders/model";
import { depositProblem, sumRupees } from "@/libs/utils/rupees";

const MAX_BYTES = 6 * 1024 * 1024;

/** 13 CSH-1 and CSH-11: money that a rider hands in, for the cash held or for the debt. */
export function HandInDialog({
  what,
  name,
  phone,
  most,
  recent,
  busy,
  error,
  onClose,
  onConfirm,
}: {
  what: "deposit" | "repayment";
  name: string;
  /** Two riders can have the same name. */
  phone: string | null;
  /** The cash held, or the debt. */
  most: string;
  /** Another one was recorded just now. */
  recent: string | null;
  busy: boolean;
  error: string | null;
  onClose: () => void;
  onConfirm: (form: FormData, key: string) => void;
}) {
  const [amount, setAmount] = useState("");
  const [method, setMethod] = useState("cash");
  const [reference, setReference] = useState("");
  const [photo, setPhoto] = useState<File | null>(null);
  const [wrong, setWrong] = useState<string | null>(null);
  // One key for this form: a second try of a saved deposit saves nothing twice.
  const [key] = useState(() => crypto.randomUUID());
  const deposit = what === "deposit";
  const high = deposit ? undefined : "Amount is more than the rider owes";
  const problem = depositProblem(amount, most, high);

  function save() {
    const missing =
      problem ??
      (method !== "cash" && !reference.trim()
        ? "Type the reference of the transfer."
        : photo && photo.size > MAX_BYTES
          ? "The photo can be up to 6 MB."
          : null);
    setWrong(missing);
    if (missing) return;
    const form = new FormData();
    form.set("amount", amount.trim());
    form.set("method", method);
    if (method !== "cash") form.set("reference", reference.trim());
    if (photo) form.set("photo", photo);
    onConfirm(form, key);
  }

  return (
    <ActionDialog
      title={`Record a ${what} from ${name}?`}
      confirm={`Record ${what}`}
      busy={busy}
      error={wrong ?? error}
      onClose={onClose}
      onConfirm={save}
    >
      {recent ? <Notice tone="warn">{recent}</Notice> : null}
      {phone ? (
        <p className="m-0">
          Phone of the rider: <b className="tabular-nums">{phone}</b>
        </p>
      ) : null}
      <p className="m-0">
        {deposit
          ? `${name} holds ${money(most)}. Count the money first, and type what you counted.`
          : `${name} owes ${money(most)} for missing cash. The cash that the rider holds stays as it is.`}{" "}
        The rider gets a message with the receipt number.
      </p>
      <Field label="Amount" htmlFor="hand-in-amount">
        <AmountInput
          id="hand-in-amount"
          autoComplete="off"
          value={amount}
          onChange={(event) => {
            setWrong(null);
            setAmount(event.target.value);
          }}
        />
      </Field>
      <Field label="How the money came" htmlFor="hand-in-method">
        <Select
          id="hand-in-method"
          value={method}
          onChange={(event) => {
            setWrong(null);
            setMethod(event.target.value);
          }}
        >
          <option value="cash">Cash</option>
          <option value="bank">Bank transfer</option>
          <option value="upi">UPI</option>
        </Select>
      </Field>
      {method === "cash" ? null : (
        <Field
          label="Reference of the transfer"
          htmlFor="hand-in-reference"
          hint="As it stands in the statement of the bank. Each transfer is recorded once."
        >
          <Input
            id="hand-in-reference"
            autoComplete="off"
            maxLength={100}
            value={reference}
            onChange={(event) => {
              setWrong(null);
              setReference(event.target.value);
            }}
          />
        </Field>
      )}
      <Field
        label="Photo of the slip (not needed)"
        htmlFor="hand-in-photo"
        hint="PDF, JPEG, PNG or WebP, up to 6 MB."
      >
        <input
          id="hand-in-photo"
          type="file"
          accept="application/pdf,image/jpeg,image/png,image/webp"
          className="text-[13.5px]"
          onChange={(event) => {
            setWrong(null);
            setPhoto(event.target.files?.[0] ?? null);
          }}
        />
      </Field>
      {problem ? null : (
        <p className="m-0" aria-live="polite">
          After this, {name} {deposit ? "holds" : "owes"}{" "}
          <b className="tabular-nums">{money(sumRupees([most, `-${amount.trim()}`]))}</b>.
        </p>
      )}
    </ActionDialog>
  );
}
