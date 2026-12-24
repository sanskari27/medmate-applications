import { ActionDialog } from "@/components/molecules/ActionDialog";
import { ReasonDialog } from "@/components/molecules/ReasonDialog";
import type { CodedReason } from "@/libs/types/approvals";
import type { OrderAction, OrderDetail } from "@/libs/types/orders";
import { money } from "@/libs/utils/orders/model";

const REASON = { limit: 240 };

const titles: Record<OrderAction, { title: string; confirm: string }> = {
  cancel: { title: "Cancel this order?", confirm: "Cancel order" },
  reassign: { title: "Find another rider?", confirm: "Find another rider" },
  "delivery-code": { title: "Make a new delivery code?", confirm: "Make new code" },
};

function outcome(action: OrderAction, order: OrderDetail, rider: string | null) {
  if (action === "delivery-code") {
    return "The old code stops working. Tell the customer to use the new one.";
  }
  if (action === "reassign") {
    return `${rider ? `${rider} loses this order.` : "If a rider has this order, they lose it."} The order is offered to riders again.`;
  }
  const customer = order.customer?.displayName ?? "The customer";
  const refund =
    order.payment?.status === "PAID"
      ? `${customer} gets back the ${money(order.payable)} they paid`
      : `${customer} gets back what they paid`;
  return `${refund}, and the items go back to stock. This cannot be undone.`;
}

export function OrderActionDialog({
  action,
  order,
  rider,
  busy,
  error,
  onConfirm,
  onClose,
}: {
  action: OrderAction;
  order: OrderDetail;
  rider: string | null;
  busy: boolean;
  error: string | null;
  onConfirm: (reason: CodedReason) => void;
  onClose: () => void;
}) {
  const dialog = { ...titles[action], busy, error, onClose };
  const text = <p className="m-0">{outcome(action, order, rider)}</p>;
  if (action === "cancel") {
    return (
      <ReasonDialog {...dialog} area="order_cancel" tone="danger" onConfirm={onConfirm}>
        {text}
        <p className="m-0">The customer reads the fixed text of the reason, never your note.</p>
      </ReasonDialog>
    );
  }
  return (
    <ActionDialog
      {...dialog}
      reason={action === "delivery-code" ? undefined : REASON}
      onConfirm={(note) => onConfirm({ reasonCode: "", note })}
    >
      {text}
    </ActionDialog>
  );
}
