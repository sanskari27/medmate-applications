import { useState } from "react";
import { Field, Input } from "@medmate/ui";
import { ActionDialog } from "@/components/molecules/ActionDialog";
import type { DecisionBody, StaffOrder } from "@/libs/types/orderPrescriptions";
import { money } from "@/libs/utils/orderPrescriptions/model";

export function DecisionDialog({
  decision,
  order,
  busy,
  error,
  onDecide,
  onClose,
}: {
  decision: DecisionBody["decision"];
  order: StaffOrder;
  busy: boolean;
  error: string | null;
  onDecide: (body: DecisionBody) => void;
  onClose: () => void;
}) {
  const [doctor, setDoctor] = useState("");
  const [missing, setMissing] = useState(false);
  const who = order.customer?.displayName ?? order.address?.receiverName ?? "the customer";
  const what = `the order of ${money(order.payable)} for ${who}`;

  if (decision === "reject") {
    return (
      <ActionDialog
        title="Reject this prescription?"
        confirm="Reject prescription"
        tone="danger"
        reason={{ label: "Rejection reason", hint: "The customer reads this.", limit: 240 }}
        busy={busy}
        error={error}
        onClose={onClose}
        onConfirm={(reason) => onDecide({ decision: "reject", reason })}
      >
        <p className="m-0">
          This cancels {what}. The items go back to stock, and any money already paid goes back.
          This cannot be undone.
        </p>
      </ActionDialog>
    );
  }
  return (
    <ActionDialog
      title="Verify and forward this order?"
      confirm="Verify and forward"
      busy={busy}
      error={missing ? "Write the doctor's name first." : error}
      onClose={onClose}
      onConfirm={() => {
        if (!doctor.trim()) setMissing(true);
        else onDecide({ decision: "approve", prescribedBy: doctor.trim() });
      }}
    >
      <p className="m-0">This sends {what} to the pharmacy to confirm.</p>
      <Field label="Doctor on the prescription" htmlFor="order-rx-doctor">
        <Input
          id="order-rx-doctor"
          value={doctor}
          maxLength={120}
          aria-required
          aria-invalid={missing}
          onChange={(event) => {
            setDoctor(event.target.value);
            setMissing(false);
          }}
        />
      </Field>
    </ActionDialog>
  );
}
