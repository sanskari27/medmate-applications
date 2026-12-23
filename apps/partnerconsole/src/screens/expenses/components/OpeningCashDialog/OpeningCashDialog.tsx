import { useState } from "react";
import { AmountInput, Button, Field, Heading, Input, Modal, Stack, Text } from "@medmate/ui";

export function OpeningCashDialog({
  today,
  saving,
  error,
  onClose,
  onSave,
}: {
  today: string;
  saving: boolean;
  error: string | null;
  onClose: () => void;
  onSave: (body: { amount: string; day: string }) => void;
}) {
  const [amount, setAmount] = useState("");
  const [day, setDay] = useState(today);
  const ready = /^\d{1,8}(\.\d{1,2})?$/.test(amount.trim()) && day !== "";
  return (
    <Modal label="Opening cash" onClose={onClose}>
      <Stack gap={3} className="p-5">
        <Heading level={3}>Opening cash</Heading>
        <Text className="text-13 text-muted">
          Count the cash in the drawer at the start of the day. The cash book starts from this
          amount. A new count for the same day replaces the old one.
        </Text>
        <Field label="Day" htmlFor="opening-cash-day">
          <Input
            id="opening-cash-day"
            type="date"
            max={today}
            value={day}
            onChange={(event) => setDay(event.target.value)}
          />
        </Field>
        <Field label="Counted cash ₹" htmlFor="opening-cash-amount">
          <AmountInput
            id="opening-cash-amount"
            value={amount}
            placeholder="0.00"
            onChange={(event) => setAmount(event.target.value)}
          />
        </Field>
        {error ? (
          <Text className="text-13 font-bold text-rose" role="alert">
            {error}
          </Text>
        ) : null}
        <Stack direction="row" justify="end" gap={2}>
          <Button type="button" variant="secondary" onClick={onClose}>
            Cancel
          </Button>
          <Button
            type="button"
            disabled={saving || !ready}
            onClick={() => onSave({ amount: amount.trim(), day })}
          >
            Save opening cash
          </Button>
        </Stack>
      </Stack>
    </Modal>
  );
}
