import { useState } from "react";
import { Button, ConfirmDialog, Field, Stack, Text } from "@medmate/ui";

const COMMENT_LIMIT = 2000;

function rejectBody(live: boolean | null) {
  const back =
    "It comes back only after the owner fixes the details and both reviews approve them.";
  if (live) return `This takes the live shop offline. ${back}`;
  if (live === null) return `If this shop is live, this takes it offline. ${back}`;
  return "The owner can update the application and submit it again.";
}

export function DecisionBar({
  note,
  live,
  busy,
  error,
  onApprove,
  onReject,
}: {
  note: string | null;
  /** Null while it is not known if the shop is live. */
  live: boolean | null;
  busy: boolean;
  error: string | null;
  onApprove: () => void;
  onReject: (comment: string) => void;
}) {
  const [open, setOpen] = useState(false);
  const [comment, setComment] = useState("");
  const [localError, setLocalError] = useState<string | null>(null);
  const [confirming, setConfirming] = useState<"approve" | "reject" | null>(null);
  const shown = localError ?? (confirming ? null : error);

  function submitReject() {
    const trimmed = comment.trim();
    if (!trimmed) {
      setLocalError("A comment is required.");
      return;
    }
    if (trimmed.length > COMMENT_LIMIT) {
      setLocalError("Comment is too long.");
      return;
    }
    setLocalError(null);
    setConfirming("reject");
  }

  function dismiss() {
    setConfirming(null);
  }

  return (
    <Stack className="gap-3 rounded-lg border border-line bg-paper px-4 py-4">
      {note ? <Text className="text-[13.5px] text-ink">{note}</Text> : null}
      {shown ? <Text className="text-[13px] font-bold text-rose">{shown}</Text> : null}
      {note ? null : (
        <Stack className="gap-3">
          {open ? (
            <Field label="Rejection comment" htmlFor="rejection-comment">
              <textarea
                id="rejection-comment"
                value={comment}
                onChange={(event) => {
                  setComment(event.target.value);
                  setLocalError(null);
                }}
                rows={4}
                className="w-full rounded-sm border border-line-2 bg-paper px-3 py-[9px] text-[13.5px] text-ink outline-none focus:border-mid focus:shadow-focus"
              />
            </Field>
          ) : null}
          <Stack direction="row" className="gap-2">
            <Button variant="primary" disabled={busy} onClick={() => setConfirming("approve")}>
              Approve
            </Button>
            {open ? (
              <Button variant="rose" disabled={busy} onClick={submitReject}>
                Reject application
              </Button>
            ) : (
              <Button variant="rose" disabled={busy} onClick={() => setOpen(true)}>
                Reject
              </Button>
            )}
          </Stack>
        </Stack>
      )}
      {confirming ? (
        <ConfirmDialog
          title={
            confirming === "approve" ? "Approve this application?" : "Reject this application?"
          }
          body={
            confirming === "approve"
              ? "This records the decision for this stage."
              : rejectBody(live)
          }
          tone={confirming === "approve" ? "positive" : "danger"}
          busy={busy}
          error={error}
          onClose={dismiss}
        >
          <Button type="button" variant="ghost" disabled={busy} onClick={dismiss}>
            Cancel
          </Button>
          <Button
            type="button"
            variant={confirming === "approve" ? "primary" : "rose"}
            disabled={busy}
            onClick={() => {
              if (confirming === "approve") onApprove();
              else onReject(comment.trim());
            }}
          >
            {confirming === "approve" ? "Approve" : "Reject application"}
          </Button>
        </ConfirmDialog>
      ) : null}
    </Stack>
  );
}
