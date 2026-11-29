import { useState } from "react";
import { Link, useParams } from "react-router-dom";
import { Button } from "@/components/ui/Button";
import { Field } from "@/components/ui/Field";
import { Input } from "@/components/ui/Input";
import { Stack } from "@/components/ui/Stack";
import { Text } from "@/components/ui/Text";
import { useAuthState } from "@/features/authentication";
import { canDecideOnlineOrders, formatWhen, money, statusLabel } from "../../model";
import { problemMessage } from "../../problemMessage";
import { useDecideOnlineOrderMutation, useOnlineOrderDetailQuery } from "../../onlineOrders.api";

export function OnlineOrderDetailPage() {
  const { orderId = "" } = useParams();
  const { session } = useAuthState();
  const canDecide = canDecideOnlineOrders(
    session?.account.pharmacyRole,
    session?.account.permissions,
  );
  const detail = useOnlineOrderDetailQuery(orderId, { skip: orderId.length === 0 });
  const [decide, decision] = useDecideOnlineOrderMutation();
  const [reason, setReason] = useState("");
  const [error, setError] = useState<string | null>(null);
  const order = detail.data;
  const pending = order?.status === "CONFIRMATION_PENDING";

  async function accept() {
    setError(null);
    const result = await decide({ id: orderId, body: { decision: "accept" } });
    if ("error" in result) {
      setError(problemMessage(result.error, "Could not accept this order"));
    }
  }

  async function reject() {
    setError(null);
    const result = await decide({
      id: orderId,
      body: { decision: "reject", reason: reason.trim() },
    });
    if ("error" in result) {
      setError(problemMessage(result.error, "Could not reject this order"));
    }
  }

  if (detail.isError) {
    return (
      <Text className="text-[13.5px] font-bold text-rose">
        {problemMessage(detail.error, "Could not load this online order")}
      </Text>
    );
  }
  if (detail.isLoading || !order) {
    return <Text className="text-[13.5px] text-muted">Loading online order</Text>;
  }

  const phone = order.customer?.phone ?? order.address?.receiverPhone ?? "Unknown";
  const name = order.customer?.displayName ?? order.address?.receiverName ?? null;

  return (
    <Stack className="gap-4">
      <Link to="/online-orders" className="text-[13px] font-bold text-mid">
        Back to online orders
      </Link>
      <Stack className="gap-1">
        <Text className="text-[15px] font-bold text-dark">{phone}</Text>
        {name ? <Text variant="muted">{name}</Text> : null}
        <Text variant="muted">
          {statusLabel(order.status)} · {order.deliveryType} · {order.paymentMethod} ·{" "}
          {formatWhen(order.createdAt)}
        </Text>
      </Stack>
      {order.address ? (
        <Stack className="gap-1">
          <Text className="text-[13px] font-bold text-dark">Delivery</Text>
          <Text className="text-[13.5px] text-ink">
            {order.address.line1}
            {order.address.line2 ? `, ${order.address.line2}` : ""}
          </Text>
          <Text variant="muted">
            {order.address.city} {order.address.pincode} · {order.address.receiverPhone}
          </Text>
          {order.deliveryInstructions ? (
            <Text variant="muted">{order.deliveryInstructions}</Text>
          ) : null}
        </Stack>
      ) : null}
      <Stack className="gap-2">
        <Text className="text-[13px] font-bold text-dark">Items</Text>
        {order.lines.map((line) => (
          <Text key={`${line.productId}-${line.pharmacyId}`} className="text-[13.5px] text-ink">
            {line.name} · {line.qty}
            {line.requiresPrescription ? " · Rx" : ""} · {money(line.lineTotal)}
          </Text>
        ))}
        <Text className="text-[13.5px] font-bold text-dark">Payable {money(order.payable)}</Text>
      </Stack>
      {order.statusNote ? (
        <Text className="text-[13.5px] text-ink-2">Reason: {order.statusNote}</Text>
      ) : null}
      {pending && canDecide ? (
        <Stack className="gap-3">
          <Field label="Rejection reason" htmlFor="online-order-reason">
            <Input
              id="online-order-reason"
              value={reason}
              onChange={(event) => setReason(event.target.value)}
              placeholder="Required only when rejecting"
            />
          </Field>
          {error ? <Text className="text-[13.5px] font-bold text-rose">{error}</Text> : null}
          <div className="flex flex-wrap gap-2">
            <Button type="button" onClick={() => void accept()} disabled={decision.isLoading}>
              Accept order
            </Button>
            <Button
              type="button"
              variant="secondary"
              onClick={() => void reject()}
              disabled={decision.isLoading || reason.trim().length === 0}
            >
              Reject
            </Button>
          </div>
        </Stack>
      ) : null}
    </Stack>
  );
}
