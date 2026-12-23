import { useState } from "react";
import { Box, Button, ConfirmDialog, Field, Heading, Input, Stack } from "@medmate/ui";
import { useAppDispatch, useAppSelector } from "@/store";
import { fetchOrder, runOrderAction, selectOrder, selectOrderAction } from "@/store/slices/orders";
import type { OrderAction, OrderDetail } from "@/libs/types/orders";
import { canCancelOrder, canReassignOrder } from "@/libs/utils/orders/model";
import { problemMessage } from "@/libs/utils/problemMessage";

const REASON_LIMIT = 240;

const prompts: Record<
  OrderAction,
  { title: string; body: string; confirm: string; tone: "danger" | "caution" }
> = {
  cancel: {
    title: "Cancel this order?",
    body: "The customer gets back what they paid and the items go back to stock. This cannot be undone.",
    confirm: "Cancel order",
    tone: "danger",
  },
  reassign: {
    title: "Find another rider?",
    body: "If a rider has this order, they lose it. The order is offered to riders again.",
    confirm: "Find another rider",
    tone: "caution",
  },
  "delivery-code": {
    title: "Make a new delivery code?",
    body: "The old code stops working. Tell the customer to use the new one.",
    confirm: "Make new code",
    tone: "caution",
  },
};

export function OrderActions({ order }: { order: OrderDetail }) {
  const dispatch = useAppDispatch();
  const action = useAppSelector(selectOrderAction);
  const detail = useAppSelector(selectOrder);
  const [reason, setReason] = useState("");
  const [pending, setPending] = useState<OrderAction | null>(null);
  const [failure, setFailure] = useState<string | null>(null);
  const busy = action.status === "loading" || detail.status === "loading";
  const prompt = pending ? prompts[pending] : null;
  const noReason = reason.trim().length === 0;

  if (!canCancelOrder(order.status)) return null;

  function ask(next: OrderAction) {
    setFailure(null);
    setPending(next);
  }

  async function confirm(next: OrderAction) {
    setFailure(null);
    try {
      await dispatch(
        runOrderAction({ id: order.id, action: next, reason: reason.trim() }),
      ).unwrap();
    } catch (error) {
      setFailure(problemMessage(error, "Could not update this order"));
      return;
    }
    await dispatch(fetchOrder(order.id));
    setPending(null);
    if (next !== "delivery-code") setReason("");
  }

  return (
    <Box className="rounded-xl border border-line bg-paper p-4 shadow-sm">
      <Heading level={3} className="text-[15px]">
        Order actions
      </Heading>
      <Stack className="mt-3 gap-3">
        <Field
          label="Reason"
          htmlFor="order-action-reason"
          hint="Needed to cancel or to find another rider."
        >
          <Input
            id="order-action-reason"
            value={reason}
            maxLength={REASON_LIMIT}
            onChange={(event) => setReason(event.target.value)}
          />
        </Field>
        <Stack direction="row" className="flex-wrap gap-2">
          <Button
            type="button"
            variant="rose"
            disabled={noReason || busy}
            onClick={() => ask("cancel")}
          >
            Cancel order
          </Button>
          {canReassignOrder(order.status) ? (
            <Button
              type="button"
              variant="line"
              disabled={noReason || busy}
              onClick={() => ask("reassign")}
            >
              Find another rider
            </Button>
          ) : null}
          <Button type="button" variant="line" disabled={busy} onClick={() => ask("delivery-code")}>
            New delivery code
          </Button>
        </Stack>
      </Stack>
      {pending && prompt ? (
        <ConfirmDialog
          title={prompt.title}
          body={prompt.body}
          tone={prompt.tone}
          busy={busy}
          error={failure}
          onClose={() => setPending(null)}
        >
          <Button type="button" variant="ghost" disabled={busy} onClick={() => setPending(null)}>
            Go back
          </Button>
          <Button
            type="button"
            variant={prompt.tone === "danger" ? "rose" : "gold"}
            disabled={busy}
            onClick={() => void confirm(pending)}
          >
            {prompt.confirm}
          </Button>
        </ConfirmDialog>
      ) : null}
    </Box>
  );
}
