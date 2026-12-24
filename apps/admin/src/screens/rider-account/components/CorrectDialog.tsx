import { useState } from "react";
import { AmountInput, Field } from "@medmate/ui";
import { ReasonDialog } from "@/components/molecules/ReasonDialog";
import type { CodedReason } from "@/libs/types/approvals";
import type { CashHolding, CashLine } from "@/libs/types/riderCash";
import { formatWhen, money } from "@/libs/utils/orders/model";
import { afterCorrection, cashWhat, riderName } from "@/libs/utils/riderCash/model";
import { depositProblem, sumRupees } from "@/libs/utils/rupees";

/** 13 CSH-2: a second entry takes back a part of a wrong one, or all of it. */
export function CorrectDialog({
  line,
  left,
  rider,
  busy,
  error,
  onClose,
  onConfirm,
}: {
  line: CashLine;
  /** What can still be taken back of it. */
  left: string;
  rider: CashHolding;
  busy: boolean;
  error: string | null;
  onClose: () => void;
  onConfirm: (body: { amount: string } & CodedReason, key: string) => void;
}) {
  const [amount, setAmount] = useState("");
  const [wrong, setWrong] = useState<string | null>(null);
  const [key] = useState(() => crypto.randomUUID());
  const problem = depositProblem(
    amount,
    left,
    `You can take back at most ${money(left)} of this entry.`,
  );
  const after = problem ? null : afterCorrection(rider, line, amount.trim());
  return (
    <ReasonDialog
      area="money_correction"
      title={`Correct receipt ${line.receipt}?`}
      confirm="Record correction"
      secondPerson="Above the limit of one person, an admin decides this first."
      busy={busy}
      error={wrong ?? error}
      onClose={onClose}
      onConfirm={(reason) => {
        setWrong(problem);
        if (!problem) onConfirm({ amount: amount.trim(), ...reason }, key);
      }}
    >
      <p className="m-0">
        {cashWhat(line)} on {formatWhen(line.at)}. {money(left)} of it can be taken back. Both
        entries stay in the list, and the rider gets a message.
      </p>
      <Field
        label="Amount to take back"
        htmlFor="correct-amount"
        hint="Only the part that is too much. Was ₹4,500 typed for ₹450? Then take back ₹4,050."
      >
        <AmountInput
          id="correct-amount"
          autoComplete="off"
          value={amount}
          onChange={(event) => {
            setWrong(null);
            setAmount(event.target.value);
          }}
        />
      </Field>
      {after ? (
        <p className="m-0" aria-live="polite">
          <b className="tabular-nums">{money(sumRupees([left, `-${amount.trim()}`]))}</b> of this
          entry stays. {riderName(rider)} then holds{" "}
          <b className="tabular-nums">{money(after.held)}</b> and owes{" "}
          <b className="tabular-nums">{money(after.owed)}</b>.
        </p>
      ) : null}
    </ReasonDialog>
  );
}
