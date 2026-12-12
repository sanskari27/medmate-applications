import { useEffect, useState, type ReactNode } from "react";
import { Link, useParams } from "react-router-dom";
import { Box, Button, Field, Heading, Input, Stack, Text } from "@medmate/ui";
import { cn } from "@/libs/utils/className";
import { useAuthState } from "@/store/slices/auth";
import {
  canDecideOnlineOrders,
  deliveryLabel,
  formatWhen,
  money,
  paymentLabel,
  shortOrderId,
  statusLabel,
  statusTone,
} from "@/libs/utils/onlineOrdersUtils/model";
import { asyncView } from "@/libs/types/asyncState";
import { actionError, problemMessage } from "@/libs/utils/problemMessage";
import { usePageChrome } from "@/components/organisms/PageChrome/PageChromeContext";
import { useAppDispatch, useAppSelector } from "@/store/hooks";
import {
  decideOrder,
  loadOnlineOrder,
  selectOnlineOrder,
  selectOnlineOrderSave,
} from "@/store/slices/onlineOrders";

function StatusPill({ status }: { status: string }) {
  return (
    <Text
      as="span"
      className={cn(
        "inline-flex items-center gap-1 rounded-full px-[9px] py-[3px] text-[11px] font-bold whitespace-nowrap",
        statusTone(status),
      )}
    >
      <Box className="inline-block h-1.5 w-1.5 shrink-0 rounded-full bg-current" />
      {statusLabel(status)}
    </Text>
  );
}

function Section({ title, children }: { title: string; children: ReactNode }) {
  return (
    <Box className="overflow-hidden rounded-md border border-line bg-paper shadow-sm">
      <Box className="border-b border-line px-[18px] py-[15px]">
        <Heading level={3} className="text-[15px]">
          {title}
        </Heading>
      </Box>
      <Box className="p-[18px]">{children}</Box>
    </Box>
  );
}

export function OnlineOrderDetailPage() {
  const { orderId = "" } = useParams();
  const { session } = useAuthState();
  const canDecide = canDecideOnlineOrders(
    session?.account.pharmacyRole,
    session?.account.permissions,
  );
  const dispatch = useAppDispatch();
  const detail = asyncView(useAppSelector(selectOnlineOrder));
  const decision = asyncView(useAppSelector(selectOnlineOrderSave));
  useEffect(() => {
    if (orderId.length === 0) return;
    void dispatch(loadOnlineOrder(orderId));
  }, [dispatch, orderId]);
  const [reason, setReason] = useState("");
  const [error, setError] = useState<string | null>(null);
  const order = detail.data;
  const pending = order?.status === "CONFIRMATION_PENDING";
  usePageChrome(
    order ? `Order ${shortOrderId(order.id)}` : undefined,
    order ? "Online order detail" : undefined,
  );

  async function accept() {
    setError(null);
    const result = await dispatch(
      decideOrder({
        id: orderId,
        body: { decision: "accept" },
        fallback: "Could not accept this order",
      }),
    );
    const fault = actionError(result, "Could not accept this order");
    if (fault) setError(fault);
  }

  async function reject() {
    setError(null);
    const result = await dispatch(
      decideOrder({
        id: orderId,
        body: { decision: "reject", reason: reason.trim() },
        fallback: "Could not reject this order",
      }),
    );
    const fault = actionError(result, "Could not reject this order");
    if (fault) setError(fault);
  }

  if (detail.isError) {
    return (
      <Box className="mx-auto max-w-[1100px]">
        <Text className="text-[12.5px] font-bold text-rose">
          {problemMessage(detail.error, "Could not load this online order")}
        </Text>
      </Box>
    );
  }

  if (detail.isLoading || !order) {
    return (
      <Box className="mx-auto max-w-[1100px]">
        <Text className="text-[13.5px] text-muted">Loading online order</Text>
      </Box>
    );
  }

  const phone = order.customer?.phone ?? order.address?.receiverPhone ?? "Unknown";
  const name = order.customer?.displayName ?? order.address?.receiverName ?? null;

  return (
    <Box className="mx-auto max-w-[1100px]">
      <Box className="mb-4">
        <Button variant="ghost" asChild>
          <Link to="/online-orders">← Online orders</Link>
        </Button>
      </Box>

      <Box className="mb-1.5 flex flex-wrap items-baseline gap-2.5">
        <Text className="font-display text-[20px] font-extrabold text-dark">{phone}</Text>
        <StatusPill status={order.status} />
      </Box>
      <Text className="mb-5 text-[13px] text-muted">
        <Text as="span" className="font-mono font-bold text-ink" title={order.id}>
          {shortOrderId(order.id)}
        </Text>
        {" · "}
        {name ? `${name} · ` : ""}
        {deliveryLabel(order.deliveryType)} · {paymentLabel(order.paymentMethod)} ·{" "}
        {formatWhen(order.createdAt)}
      </Text>

      <Stack className="gap-4">
        {order.address ? (
          <Section title="Delivery">
            <Stack className="gap-1.5">
              <Text className="text-[13.5px] font-bold text-ink">
                {order.address.receiverName}
                <Text as="span" className="ml-2 font-normal text-muted">
                  {order.address.receiverPhone}
                </Text>
              </Text>
              <Text className="text-[13.5px] text-ink-2">
                {order.address.line1}
                {order.address.line2 ? `, ${order.address.line2}` : ""}
              </Text>
              <Text className="text-[13px] text-muted">
                {[order.address.landmark, order.address.city, order.address.pincode]
                  .filter(Boolean)
                  .join(" · ")}
              </Text>
              {order.address.label ? (
                <Text
                  as="span"
                  className="mt-1 inline-flex w-fit items-center rounded-full bg-gray-pill px-[9px] py-[3px] text-[11px] font-bold text-muted"
                >
                  {order.address.label}
                </Text>
              ) : null}
              {order.deliveryInstructions ? (
                <Text className="mt-2 rounded-sm border border-line bg-wash-2 px-3 py-2.5 text-[13px] text-ink-2">
                  {order.deliveryInstructions}
                </Text>
              ) : null}
            </Stack>
          </Section>
        ) : null}

        <Section title="Items">
          <Box className="overflow-x-auto">
            <table className="w-full border-separate border-spacing-0 text-[13.5px]">
              <thead>
                <tr>
                  {["Product", "Qty", "Unit", "Total"].map((heading) => (
                    <th
                      key={heading}
                      className={cn(
                        "bg-wash-2 px-3.5 py-[11px] text-[10.5px] font-bold tracking-[0.07em] whitespace-nowrap text-muted uppercase",
                        heading === "Product" ? "text-left" : "text-right",
                      )}
                    >
                      {heading}
                    </th>
                  ))}
                </tr>
              </thead>
              <tbody>
                {order.lines.map((line) => (
                  <tr key={`${line.productId}-${line.pharmacyId}`}>
                    <td className="border-t border-line px-3.5 py-[11px]">
                      <Text className="font-bold text-ink">{line.name}</Text>
                      {line.requiresPrescription ? (
                        <Text
                          as="span"
                          className="mt-1 inline-flex items-center rounded-full bg-amber-bg px-[9px] py-[3px] text-[11px] font-bold text-gold-d"
                        >
                          Rx required
                        </Text>
                      ) : null}
                    </td>
                    <td className="border-t border-line px-3.5 py-[11px] text-right tabular-nums text-ink-2">
                      {line.qty}
                    </td>
                    <td className="border-t border-line px-3.5 py-[11px] text-right whitespace-nowrap tabular-nums text-ink-2">
                      {money(line.unitPrice)}
                    </td>
                    <td className="border-t border-line px-3.5 py-[11px] text-right font-bold whitespace-nowrap tabular-nums text-ink">
                      {money(line.lineTotal)}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </Box>
          <Box className="mt-4 space-y-1.5 border-t border-line pt-3.5">
            <Stack direction="row" justify="between" className="text-[13px] text-muted">
              <Text as="span">Merchandise</Text>
              <Text as="span" className="tabular-nums">
                {money(order.merchandise)}
              </Text>
            </Stack>
            <Stack direction="row" justify="between" className="text-[13px] text-muted">
              <Text as="span">Delivery</Text>
              <Text as="span" className="tabular-nums">
                {money(order.delivery)}
              </Text>
            </Stack>
            {order.discount && order.discount !== "0" && order.discount !== "0.00" ? (
              <Stack direction="row" justify="between" className="text-[13px] text-muted">
                <Text as="span">Discount</Text>
                <Text as="span" className="tabular-nums">
                  −{money(order.discount)}
                </Text>
              </Stack>
            ) : null}
            <Stack
              direction="row"
              justify="between"
              className="pt-1 text-[14.5px] font-extrabold text-dark"
            >
              <Text as="span">Payable</Text>
              <Text as="span" className="tabular-nums">
                {money(order.payable)}
              </Text>
            </Stack>
          </Box>
        </Section>

        {order.statusNote ? (
          <Box className="rounded-md border border-line bg-rose-bg/40 px-[18px] py-3.5 shadow-sm">
            <Text className="text-[12px] font-bold tracking-[0.06em] text-rose uppercase">
              Status note
            </Text>
            <Text className="mt-1 text-[13.5px] text-ink">{order.statusNote}</Text>
          </Box>
        ) : null}

        {pending && canDecide ? (
          <Box className="overflow-hidden rounded-md border border-line bg-paper shadow-sm">
            <Box className="border-b border-line px-[18px] py-[15px]">
              <Heading level={3} className="text-[15px]">
                Decision
              </Heading>
              <Text className="mt-1 text-[12.5px] text-muted">
                Accept to start fulfillment, or reject with a short reason for the customer.
              </Text>
            </Box>
            <Box className="p-[18px]">
              <Field label="Rejection reason" htmlFor="online-order-reason">
                <Input
                  id="online-order-reason"
                  value={reason}
                  onChange={(event) => setReason(event.target.value)}
                  placeholder="Required only when rejecting"
                />
              </Field>
              {error ? (
                <Text className="mt-3 text-[12.5px] font-bold text-rose">{error}</Text>
              ) : null}
            </Box>
            <Stack
              direction="row"
              align="center"
              justify="end"
              className="gap-2.5 border-t border-line px-5 py-3.5"
            >
              <Button
                type="button"
                variant="rose"
                onClick={() => void reject()}
                disabled={decision.isLoading || reason.trim().length === 0}
              >
                Reject
              </Button>
              <Button type="button" onClick={() => void accept()} disabled={decision.isLoading}>
                Accept order
              </Button>
            </Stack>
          </Box>
        ) : null}
      </Stack>
    </Box>
  );
}
