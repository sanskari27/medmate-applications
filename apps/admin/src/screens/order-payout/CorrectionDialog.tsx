import { useState } from "react";
import { AmountInput, Field, Select } from "@medmate/ui";
import { ReasonDialog } from "@/components/molecules/ReasonDialog";
import type { CodedReason } from "@/libs/types/approvals";
import type { Entry } from "@/libs/types/payouts";
import { money } from "@/libs/utils/orders/model";

/** 12 PAY-8. With `wrong`, it takes back an earlier correction, so the direction is fixed. */
export function CorrectionDialog({
  wrong,
  busy,
  error,
  onClose,
  onConfirm,
}: {
  wrong: Entry | null;
  busy: boolean;
  error: string | null;
  onClose: () => void;
  onConfirm: (amount: string, reason: CodedReason) => void;
}) {
  const [way, setWay] = useState(wrong && !wrong.parts.amount.startsWith("-") ? "less" : "more");
  const [amount, setAmount] = useState("");
  const [minus, setMinus] = useState(false);
  const typed = amount.trim();
  return (
    <ReasonDialog
      area="money_correction"
      title={wrong ? "Take back this correction?" : "Correct the payout of this order?"}
      confirm="Send for approval"
      secondPerson="An admin decides this. Nothing changes before that."
      busy={busy}
      error={error}
      onClose={onClose}
      onConfirm={(reason) => {
        // Two signs could turn "more" into "less".
        if (typed.startsWith("-")) setMinus(true);
        else onConfirm(way === "less" && typed ? `-${typed}` : typed, reason);
      }}
    >
      <p className="m-0">
        {wrong
          ? `The correction was ${money(wrong.parts.amount)}. You can take back all of it or a part.`
          : "No amount is changed. A new entry goes into the next payment of this pharmacy."}
      </p>
      {wrong ? null : (
        <Field label="The pharmacy gets" htmlFor="correction-way">
          <Select id="correction-way" value={way} onChange={(event) => setWay(event.target.value)}>
            <option value="more">More money</option>
            <option value="less">Less money</option>
          </Select>
        </Field>
      )}
      <Field
        label="Amount"
        htmlFor="correction-amount"
        error={minus ? "Type the amount without a minus." : undefined}
      >
        <AmountInput
          id="correction-amount"
          autoComplete="off"
          value={amount}
          aria-invalid={minus}
          onChange={(event) => {
            setAmount(event.target.value);
            setMinus(false);
          }}
        />
      </Field>
    </ReasonDialog>
  );
}
