import { ActionDialog } from "@/components/molecules/ActionDialog";
import { ReasonDialog } from "@/components/molecules/ReasonDialog";
import type { CodedReason } from "@/libs/types/approvals";

export type BlockAction = "request" | "approve" | "reject" | "block" | "unblock";

const PROMPTS: Record<
  BlockAction,
  { title: (name: string) => string; body: (name: string) => string; confirm: string }
> = {
  request: {
    title: (name) => `Ask to block ${name}?`,
    body: (name) => `${name} stays active until an admin decides.`,
    confirm: "Ask to block",
  },
  approve: {
    title: (name) => `Approve the block of ${name}?`,
    body: (name) => `The owner of ${name} is restricted and pharmacy staff cannot sign in.`,
    confirm: "Approve block",
  },
  reject: {
    title: (name) => `Reject the block request for ${name}?`,
    body: (name) => `${name} stays active.`,
    confirm: "Reject request",
  },
  block: {
    title: (name) => `Block ${name}?`,
    body: (name) => `The owner of ${name} is restricted and pharmacy staff cannot sign in.`,
    confirm: "Block pharmacy",
  },
  unblock: {
    title: (name) => `Unblock ${name}?`,
    body: (name) => `The owner and the pharmacy staff of ${name} can sign in again.`,
    confirm: "Unblock pharmacy",
  },
};

export function BlockDialog({
  action,
  name,
  busy,
  error,
  onConfirm,
  onClose,
}: {
  action: BlockAction;
  name: string;
  busy: boolean;
  error: string | null;
  onConfirm: (reason: CodedReason) => void;
  onClose: () => void;
}) {
  const prompt = PROMPTS[action];
  const dialog = {
    title: prompt.title(name),
    confirm: prompt.confirm,
    children: <p className="m-0">{prompt.body(name)}</p>,
    busy,
    error,
    onClose,
  };
  if (action === "request" || action === "block") {
    return (
      <ReasonDialog
        {...dialog}
        area="pharmacy_stop"
        tone="danger"
        secondPerson={action === "request" ? "An admin must approve this request." : undefined}
        onConfirm={onConfirm}
      />
    );
  }
  return (
    <ActionDialog
      {...dialog}
      tone={action === "approve" ? "danger" : "plain"}
      // A decision on a request keeps the reason of the request.
      reason={action === "unblock" ? { limit: 2000 } : undefined}
      onConfirm={(note) => onConfirm({ reasonCode: "", note })}
    />
  );
}
