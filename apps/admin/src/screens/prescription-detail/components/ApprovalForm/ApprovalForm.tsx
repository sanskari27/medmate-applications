import { useState } from "react";
import { Button, Field, Input, Text } from "@medmate/ui";
import type { DecisionBody } from "@/libs/types/prescriptions";

export type Approval = Extract<DecisionBody, { decision: "approve" }>;

const EMPTY = { productId: "", quantity: "1" };

function wholeQty(value: string): number | null {
  if (!/^\d+$/.test(value)) return null;
  const qty = Number(value);
  return qty < 1 || qty > 99 ? null : qty;
}

export function ApprovalForm({
  busy,
  onApprove,
}: {
  busy: boolean;
  onApprove: (approval: Approval) => void;
}) {
  const [medicines, setMedicines] = useState([EMPTY]);
  const [doctor, setDoctor] = useState("");
  const [expiresOn, setExpiresOn] = useState("");
  const ready =
    medicines.every((row) => row.productId.trim() && wholeQty(row.quantity) != null) &&
    doctor.trim().length > 0 &&
    expiresOn.length > 0;

  function change(index: number, next: Partial<typeof EMPTY>) {
    setMedicines((rows) => rows.map((row, at) => (at === index ? { ...row, ...next } : row)));
  }

  function approve() {
    onApprove({
      decision: "approve",
      expiresOn,
      prescribedBy: doctor.trim(),
      lines: medicines.map((row) => ({
        productId: row.productId.trim(),
        qty: Number(row.quantity),
      })),
    });
  }

  return (
    // Not a <form>: Enter, which a barcode scanner also sends, must not approve.
    <div className="grid gap-4">
      <Text className="text-[13px] text-muted">
        Enter every medicine on the prescription. The customer can order only the medicines you
        list.
      </Text>
      {medicines.map((row, index) => {
        const suffix = index === 0 ? "" : ` ${index + 1}`;
        return (
          <div key={index} className="grid grid-cols-[minmax(0,1fr)_84px] gap-x-3 gap-y-1">
            <Field label={`Product id${suffix}`} htmlFor={`medicine-product-${index}`}>
              <Input
                id={`medicine-product-${index}`}
                value={row.productId}
                onChange={(event) => change(index, { productId: event.target.value })}
              />
            </Field>
            <Field label={`Quantity${suffix}`} htmlFor={`medicine-qty-${index}`}>
              <Input
                id={`medicine-qty-${index}`}
                inputMode="numeric"
                value={row.quantity}
                onChange={(event) => change(index, { quantity: event.target.value })}
              />
            </Field>
            {index > 0 ? (
              <Button
                type="button"
                variant="link"
                size="sm"
                className="w-fit"
                onClick={() => setMedicines((rows) => rows.filter((_, at) => at !== index))}
              >
                Remove medicine {index + 1}
              </Button>
            ) : null}
          </div>
        );
      })}
      <Button
        type="button"
        variant="line"
        size="sm"
        className="w-fit"
        onClick={() => setMedicines((rows) => [...rows, EMPTY])}
      >
        Add another medicine
      </Button>
      <Field label="Doctor on the prescription" htmlFor="medicine-doctor">
        <Input
          id="medicine-doctor"
          value={doctor}
          maxLength={120}
          onChange={(event) => setDoctor(event.target.value)}
        />
      </Field>
      <Field label="Expiry" htmlFor="medicine-expiry">
        <Input
          id="medicine-expiry"
          type="date"
          value={expiresOn}
          onChange={(event) => setExpiresOn(event.target.value)}
        />
      </Field>
      <Button type="button" disabled={!ready || busy} onClick={approve}>
        Approve
      </Button>
    </div>
  );
}
