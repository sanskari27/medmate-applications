import { useParams } from "react-router-dom";
import { Button } from "@medmate/ui";
import { Notice } from "@/components/molecules/Notice";
import { RecordLink } from "@/components/molecules/RecordLink";
import { StatusPill } from "@/components/molecules/StatusPill";
import { LoadedRecord, RecordPage } from "@/components/organisms";
import { useAction } from "@/libs/hooks/useAction";
import { useAsked } from "@/libs/hooks/useAsked";
import { useLoad } from "@/libs/hooks/useLoad";
import type { CodedReason } from "@/libs/types/approvals";
import type { AdminOrderDetail, OrderAction } from "@/libs/types/orders";
import {
  canCancelOrder,
  canReassignOrder,
  formatWhen,
  shortId,
  statusLabel,
  statusTone,
} from "@/libs/utils/orders/model";
import { useAppDispatch, useAppSelector } from "@/store";
import { useCan } from "@/store/slices/auth";
import { fetchOrder, runOrderAction, selectOrder } from "@/store/slices/orders";
import { OrderActionDialog } from "./components/OrderActionDialog";
import { OrderFiles } from "./components/OrderFiles";
import { OrderMoney } from "./components/OrderMoney";
import { OrderOverview } from "./components/OrderOverview";
import { OrderPeople } from "./components/OrderPeople";

const DONE: Record<OrderAction, string> = {
  cancel: "The order is cancelled.",
  reassign: "The order is offered to riders again.",
  "delivery-code": "The new delivery code is ready. Tell it to the customer.",
};

const BACK = { to: "/orders", label: "Orders" };

export function OrderDetailPage() {
  const { orderId = "" } = useParams();
  const dispatch = useAppDispatch();
  const detail = useAppSelector(selectOrder);
  const reload = useLoad(() => dispatch(fetchOrder(orderId)), orderId);
  return (
    <LoadedRecord
      title="Order"
      back={BACK}
      state={detail}
      arg={orderId}
      loading="Loading order"
      failed="Could not load this order"
      onRetry={reload}
    >
      {(data) => <OrderRecord detail={data} />}
    </LoadedRecord>
  );
}

function OrderRecord({ detail }: { detail: AdminOrderDetail }) {
  const { order, rider, bills } = detail;
  const can = useCan();
  const dispatch = useAppDispatch();
  const action = useAction("Could not update this order");
  const { busy, error, notice, run } = action;
  const {
    asked: open,
    ask,
    close,
    problem,
  } = useAsked<OrderAction>(action, () => [
    order.status,
    order.payment?.status,
    rider?.displayName,
  ]);
  const acts = can("orders:act") && canCancelOrder(order.status);

  async function confirm(what: OrderAction, reason: CodedReason) {
    const done = await run(
      () => dispatch(runOrderAction({ id: order.id, action: what, reason })).unwrap(),
      DONE[what],
    );
    if (done) close();
  }

  const name = order.customer?.displayName ?? order.address?.receiverName;
  const phone = order.customer?.phone ?? order.address?.receiverPhone;
  return (
    <RecordPage
      title={`Order ${shortId(order.id)}`}
      back={BACK}
      status={<StatusPill tone={statusTone(order.status)} label={statusLabel(order.status)} />}
      sub={[
        name,
        phone,
        `Placed ${formatWhen(order.createdAt)}`,
        `Updated ${formatWhen(order.updatedAt)}`,
      ]
        .filter(Boolean)
        .join(" · ")}
      notice={notice}
      error={problem}
      warnings={
        <>
          {order.status === "PRESCRIPTION_PENDING" && can("prescriptions:act") ? (
            <Notice tone="warn">
              This order is waiting for prescription review.{" "}
              <RecordLink
                to={`/order-prescriptions/${order.id}`}
                className="text-inherit underline"
              >
                Review the prescription
              </RecordLink>
            </Notice>
          ) : null}
          {order.statusNote ? <Notice tone="warn">{order.statusNote}</Notice> : null}
        </>
      }
      actions={
        acts ? (
          <>
            {canReassignOrder(order.status) ? (
              <Button type="button" variant="line" onClick={() => ask("reassign")}>
                Find another rider
              </Button>
            ) : null}
            <Button type="button" variant="line" onClick={() => ask("delivery-code")}>
              New delivery code
            </Button>
          </>
        ) : null
      }
      danger={
        acts ? (
          <Button type="button" variant="rose" onClick={() => ask("cancel")}>
            Cancel order
          </Button>
        ) : null
      }
      history={{ type: "order", id: order.id }}
      tabs={[
        {
          id: "overview",
          label: "Overview",
          content: <OrderOverview order={order} showCode={can("orders:act")} />,
        },
        { id: "files", label: "Files", content: <OrderFiles detail={detail} /> },
        { id: "money", label: "Money", content: <OrderMoney order={order} bills={bills} /> },
      ]}
      aside={<OrderPeople detail={detail} />}
    >
      {open ? (
        <OrderActionDialog
          action={open}
          order={order}
          rider={rider?.displayName ?? null}
          busy={busy}
          error={error}
          onClose={close}
          onConfirm={(reason) => void confirm(open, reason)}
        />
      ) : null}
    </RecordPage>
  );
}
