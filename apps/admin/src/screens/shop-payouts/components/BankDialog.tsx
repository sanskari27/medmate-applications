import { useState } from "react";
import { Field, Input, Select } from "@medmate/ui";
import { ActionDialog } from "@/components/molecules/ActionDialog";

const MAX_BYTES = 6 * 1024 * 1024;

/** 12 PAY-1. The number lives only in this dialog, and never in an address or in the store. */
export function BankDialog({
  name,
  busy,
  error,
  onClose,
  onConfirm,
}: {
  name: string;
  busy: boolean;
  error: string | null;
  onClose: () => void;
  onConfirm: (body: FormData) => void;
}) {
  const [kind, setKind] = useState("bank");
  const [holder, setHolder] = useState("");
  const [number, setNumber] = useState("");
  const [ifsc, setIfsc] = useState("");
  const [proof, setProof] = useState<File | null>(null);
  const [wrong, setWrong] = useState<string | null>(null);
  const bank = kind === "bank";

  function save() {
    const problem = !proof
      ? "Add the proof file."
      : proof.size > MAX_BYTES
        ? "The file can be up to 6 MB."
        : null;
    setWrong(problem);
    if (problem) return;
    const body = new FormData();
    body.set("kind", kind);
    body.set("number", number.trim());
    if (bank) {
      body.set("holder", holder.trim());
      body.set("ifsc", ifsc.trim());
    }
    body.set("proof", proof!);
    onConfirm(body);
  }

  const fields = [
    ...(bank ? ([["bank-holder", "Account holder", holder, setHolder]] as const) : []),
    ["bank-number", bank ? "Account number" : "UPI id", number, setNumber] as const,
    ...(bank ? ([["bank-ifsc", "IFSC", ifsc, setIfsc]] as const) : []),
  ];

  return (
    <ActionDialog
      title={`Record bank details of ${name}?`}
      confirm="Record bank details"
      secondPerson="The details stay on hold. Somebody calls the owner on the stored phone number, and then an admin confirms them."
      busy={busy}
      error={wrong ?? error}
      onClose={onClose}
      onConfirm={save}
    >
      <p className="m-0">
        Nothing is paid to this pharmacy until the new details are confirmed. A payment that was not
        sent yet is withdrawn. The owner gets a message.
      </p>
      <Field label="Pay to" htmlFor="bank-kind">
        <Select id="bank-kind" value={kind} onChange={(event) => setKind(event.target.value)}>
          <option value="bank">Bank account</option>
          <option value="upi">UPI id</option>
        </Select>
      </Field>
      {fields.map(([id, label, value, set]) => (
        <Field key={id} label={label} htmlFor={id}>
          <Input
            id={id}
            autoComplete="off"
            maxLength={100}
            value={value}
            onChange={(event) => set(event.target.value)}
          />
        </Field>
      ))}
      <Field
        label="Proof"
        htmlFor="bank-proof"
        hint="A cancelled cheque or a bank letter with the name and the number. PDF, JPEG, PNG or WebP, up to 6 MB."
      >
        <input
          id="bank-proof"
          type="file"
          accept="application/pdf,image/jpeg,image/png,image/webp"
          className="text-[13.5px]"
          onChange={(event) => {
            setWrong(null);
            setProof(event.target.files?.[0] ?? null);
          }}
        />
      </Field>
    </ActionDialog>
  );
}
