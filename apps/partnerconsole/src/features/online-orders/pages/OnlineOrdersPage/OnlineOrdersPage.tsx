import { Link } from "react-router-dom";
import { Box } from "@/components/ui/Box";
import { Button } from "@/components/ui/Button";
import { Heading } from "@/components/ui/Heading";
import { IconTruck } from "@/components/ui/Icon";
import { Stack } from "@/components/ui/Stack";
import { Text } from "@/components/ui/Text";
import { cn } from "@/utils/className";
import {
  deliveryLabel,
  formatWhen,
  money,
  paymentLabel,
  shortOrderId,
  statusLabel,
  statusTone,
} from "../../model";
import { problemMessage } from "../../problemMessage";
import { useListOnlineOrdersQuery } from "../../onlineOrders.api";
import type { OnlineOrder } from "../../types";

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

function customerLabel(row: OnlineOrder) {
  return row.customer?.phone ?? row.address?.receiverPhone ?? "Unknown customer";
}

function customerName(row: OnlineOrder) {
  return row.customer?.displayName ?? row.address?.receiverName ?? null;
}

export function OnlineOrdersPage() {
  const list = useListOnlineOrdersQuery();
  const orders = list.data?.orders ?? [];

  if (list.isLoading && !list.data) {
    return <Text className="text-[13.5px] text-muted">Loading online orders</Text>;
  }

  return (
    <Box className="mx-auto max-w-[1680px]">
      <Box className="mb-4">
        <Heading level={2}>Waiting for confirmation</Heading>
        <Text className="text-[13px] text-muted">
          Accept or reject customer orders before fulfillment
        </Text>
      </Box>

      {list.isError ? (
        <Text className="mb-3 text-[12.5px] font-bold text-rose">
          {problemMessage(list.error, "Could not load online orders")}
        </Text>
      ) : null}

      <Box className="overflow-hidden rounded-md border border-line bg-paper shadow-sm">
        {orders.length === 0 && !list.isError ? (
          <Box className="px-6 py-12 text-center">
            <Box className="mx-auto mb-3 grid h-11 w-11 place-items-center rounded-xl bg-wash text-mid">
              <IconTruck size={22} />
            </Box>
            <Text className="text-[15px] font-bold text-dark">No online orders waiting</Text>
            <Text className="mt-1.5 text-[13px] text-muted">
              Customer orders ready for accept or reject appear here.
            </Text>
          </Box>
        ) : (
          <Box className="overflow-x-auto">
            <table className="w-full border-separate border-spacing-0 text-[13.5px]">
              <thead>
                <tr>
                  {[
                    "Order",
                    "Customer",
                    "Delivery",
                    "Payment",
                    "Items",
                    "Payable",
                    "Status",
                    "Placed",
                  ].map((heading) => (
                    <th
                      key={heading}
                      className={cn(
                        "bg-wash-2 px-3.5 py-[11px] text-[10.5px] font-bold tracking-[0.07em] whitespace-nowrap text-muted uppercase",
                        ["Items", "Payable"].includes(heading) ? "text-right" : "text-left",
                      )}
                    >
                      {heading}
                    </th>
                  ))}
                </tr>
              </thead>
              <tbody>
                {orders.map((row) => {
                  const name = customerName(row);
                  return (
                    <tr key={row.id} className="hover:bg-wash-2/70">
                      <td className="border-t border-line px-3.5 py-[11px] font-mono font-bold whitespace-nowrap text-ink">
                        <Button variant="link" asChild>
                          <Link to={`/online-orders/${row.id}`} title={row.id}>
                            {shortOrderId(row.id)}
                          </Link>
                        </Button>
                      </td>
                      <td className="border-t border-line px-3.5 py-[11px]">
                        <Button variant="link" asChild>
                          <Link to={`/online-orders/${row.id}`}>{customerLabel(row)}</Link>
                        </Button>
                        {name ? (
                          <Text as="span" className="mt-0.5 block text-[11.5px] text-muted">
                            {name}
                          </Text>
                        ) : null}
                      </td>
                      <td className="border-t border-line px-3.5 py-[11px] text-ink-2">
                        {deliveryLabel(row.deliveryType)}
                      </td>
                      <td className="border-t border-line px-3.5 py-[11px] text-ink-2">
                        {paymentLabel(row.paymentMethod)}
                      </td>
                      <td className="border-t border-line px-3.5 py-[11px] text-right tabular-nums text-ink-2">
                        {row.lines.length}
                      </td>
                      <td className="border-t border-line px-3.5 py-[11px] text-right font-bold whitespace-nowrap tabular-nums text-ink">
                        {money(row.payable)}
                      </td>
                      <td className="border-t border-line px-3.5 py-[11px]">
                        <StatusPill status={row.status} />
                      </td>
                      <td className="border-t border-line px-3.5 py-[11px] whitespace-nowrap text-muted">
                        <time dateTime={row.createdAt}>{formatWhen(row.createdAt)}</time>
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </Box>
        )}
      </Box>

      {orders.length > 0 ? (
        <Stack direction="row" align="center" className="mt-3 gap-2">
          <Text className="text-[12.5px] text-muted">
            {orders.length} order{orders.length === 1 ? "" : "s"} in queue
          </Text>
        </Stack>
      ) : null}
    </Box>
  );
}
