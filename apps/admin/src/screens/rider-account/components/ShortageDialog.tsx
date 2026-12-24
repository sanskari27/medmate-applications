import { useState } from "react";
import { AmountInput, Field } from "@medmate/ui";
import { ActionDialog } from "@/components/molecules/ActionDialog";
import { money } from "@/libs/utils/orders/model";
import { depositProblem } from "@/libs/utils/rupees";

/** 13 CSH-5: the rider cannot hand in this cash, and owes it from then on. */
export function ShortageDialog({
  name,
  held,
  busy,
  error,
  onClose,
  onConfirm,
}: {
  name: string;
  held: string;
  busy: boolean;
  error: string | null;
  onClose: () => void;
  onConfirm: (amount: string, reason: string) => void;
}) {
  const [amount, setAmount] = useState("");
  const [wrong, setWrong] = useState<string | null>(null);
  return (
    <ActionDialog
      title={`Record missing cash of ${name}?`}
      confirm="Send for approval"
      tone="danger"
      secondPerson="An admin decides this, and never the person who asks. Nothing changes before that."
      reason={{ label: "What happened", hint: "Only staff read this.", limit: 500 }}
      busy={busy}
      error={wrong ?? error}
      onClose={onClose}
      onConfirm={(reason) => {
        const problem = depositProblem(amount, held);
        setWrong(problem);
        if (!problem) onConfirm(amount.trim(), reason);
      }}
    >
      <p className="m-0">
        {name} holds {money(held)}. After the approval the missing part is no longer cash held, but
        a debt. The rider gets a message, and the debt still counts for the limits of cash-outs and
        cash orders.
      </p>
      <Field label="Missing amount" htmlFor="shortage-amount">
        <AmountInput
          id="shortage-amount"
          autoComplete="off"
          value={amount}
          onChange={(event) => {
            setWrong(null);
            setAmount(event.target.value);
          }}
        />
      </Field>
    </ActionDialog>
  );
}
