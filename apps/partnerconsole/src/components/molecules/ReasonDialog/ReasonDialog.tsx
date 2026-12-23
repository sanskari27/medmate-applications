import { useState } from "react";
import { Button, Field, Heading, Input, Modal, Stack, Text } from "@medmate/ui";

/** Asks for the reason that the server stores with a correction. */
export function ReasonDialog({
  title,
  body,
  action,
  saving,
  error,
  onClose,
  onConfirm,
}: {
  title: string;
  body: string;
  action: string;
  saving: boolean;
  error: string | null;
  onClose: () => void;
  onConfirm: (reason: string) => void;
}) {
  const [reason, setReason] = useState("");
  return (
    <Modal label={title} onClose={onClose}>
      <Stack gap={3} className="p-5">
        <Heading level={3}>{title}</Heading>
        <Text className="text-13 text-muted">{body}</Text>
        <Field label="Reason" htmlFor="correction-reason">
          <Input
            id="correction-reason"
            maxLength={200}
            value={reason}
            onChange={(event) => setReason(event.target.value)}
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
            variant="rose"
            disabled={saving || !reason.trim()}
            onClick={() => onConfirm(reason.trim())}
          >
            {action}
          </Button>
        </Stack>
      </Stack>
    </Modal>
  );
}
