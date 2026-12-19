import { useEffect } from "react";
import { Link, useNavigate } from "react-router-dom";
import { Box, Button, DataTable, Stack, Text } from "@medmate/ui";
import { IconTruck } from "@/components/atoms/Icon";
import { displayPhone } from "@/libs/utils/phoneUtils";
import { cn } from "@/libs/utils/className";
import {
  deliveryLabel,
  formatWhen,
  money,
  paymentLabel,
  shortOrderId,
  statusLabel,
  statusTone,
} from "@/libs/utils/onlineOrdersUtils/model";
import { asyncView } from "@/libs/types/asyncState";
import { problemMessage } from "@/libs/utils/problemMessage";
import { saveServerCsv } from "@/libs/utils/csvUtils/csv";
import { usePageExport } from "@/components/organisms/PageChrome/PageChromeContext";
import { useAppDispatch, useAppSelector } from "@/store/hooks";
import {
  loadOnlineOrders,
  selectOnlineOrderRows,
  selectOnlineOrders,
} from "@/store/slices/onlineOrders";
import type { OnlineOrder } from "@/libs/utils/onlineOrdersUtils/types";

function StatusPill({ status }: { status: string }) {
  return (
    <Text
      as="span"
      className={cn(
        "inline-flex items-center gap-1 rounded-full px-[9px] py-[3px] text-xs font-bold whitespace-nowrap",
        statusTone(status),
      )}
    >
      <Box className="inline-block h-1.5 w-1.5 shrink-0 rounded-full bg-current" />
      {statusLabel(status)}
    </Text>
  );
}

function customerLabel(row: OnlineOrder) {
  return row.address?.receiverPhone ? displayPhone(row.address.receiverPhone) : "Unknown customer";
}

function customerName(row: OnlineOrder) {
  return row.address?.receiverName ?? null;
}

export function OnlineOrdersPage() {
  const navigate = useNavigate();
  const dispatch = useAppDispatch();
  const list = asyncView(useAppSelector(selectOnlineOrders));
  useEffect(() => {
    void dispatch(loadOnlineOrders());
    const timer = window.setInterval(() => void dispatch(loadOnlineOrders()), 10_000);
    return () => window.clearInterval(timer);
  }, [dispatch]);
  const orders = useAppSelector(selectOnlineOrderRows);
  usePageExport({
    run: () => saveServerCsv("online-orders.csv", "/api/v1/pharmacy/online-orders/export"),
  });

  if (list.isLoading && !list.data) {
    return <Text className="text-sm text-muted">Loading online orders</Text>;
  }

  return (
    <Box className="mx-auto max-w-[1680px]">
      {list.isError ? (
        <Text className="mb-3 text-13 font-bold text-rose">
          {problemMessage(list.error, "Could not load online orders")}
        </Text>
      ) : null}

      <Box className="overflow-hidden rounded-md border border-line bg-paper shadow-sm">
        {orders.length === 0 && !list.isError ? (
          <Box className="px-6 py-12 text-center">
            <Box className="mx-auto mb-3 grid h-11 w-11 place-items-center rounded-xl bg-wash text-mid">
              <IconTruck size={22} />
            </Box>
            <Text className="text-base font-bold text-dark">No online orders waiting</Text>
            <Text className="mt-1.5 text-13 text-muted">
              Customer orders ready for accept or reject appear here.
            </Text>
          </Box>
        ) : (
          <DataTable
            className="rounded-none border-0 shadow-none"
            rows={orders}
            rowKey={(row) => row.id}
            onRowActivate={(row) => navigate(`/online-orders/${row.id}`)}
            columns={[
              {
                key: "order",
                header: "Order",
                cellClassName: "font-bold whitespace-nowrap text-ink",
                render: (row) => (
                  <Button variant="link" asChild>
                    <Link to={`/online-orders/${row.id}`} title={row.id}>
                      {shortOrderId(row.id)}
                    </Link>
                  </Button>
                ),
              },
              {
                key: "customer",
                header: "Customer",
                render: (row) => (
                  <>
                    <Button variant="link" asChild>
                      <Link to={`/online-orders/${row.id}`}>{customerLabel(row)}</Link>
                    </Button>
                    {customerName(row) ? (
                      <Text as="span" className="mt-0.5 block text-xs text-muted">
                        {customerName(row)}
                      </Text>
                    ) : null}
                  </>
                ),
              },
              {
                key: "delivery",
                header: "Delivery",
                cellClassName: "text-ink-2",
                render: (row) => deliveryLabel(row.deliveryType),
              },
              {
                key: "payment",
                header: "Payment",
                cellClassName: "text-ink-2",
                render: (row) => paymentLabel(row.paymentMethod),
              },
              {
                key: "items",
                header: "Items",
                align: "right",
                cellClassName: "tabular-nums text-ink-2",
                render: (row) => row.lines.length,
              },
              {
                key: "payable",
                header: "Payable",
                align: "right",
                cellClassName: "font-bold whitespace-nowrap tabular-nums text-ink",
                render: (row) => money(row.payable),
              },
              {
                key: "status",
                header: "Status",
                render: (row) => <StatusPill status={row.status} />,
              },
              {
                key: "placed",
                header: "Placed",
                cellClassName: "whitespace-nowrap text-muted",
                render: (row) => <time dateTime={row.createdAt}>{formatWhen(row.createdAt)}</time>,
              },
            ]}
          />
        )}
      </Box>

      {orders.length > 0 ? (
        <Stack direction="row" align="center" className="mt-3 gap-2">
          <Text className="text-13 text-muted">
            {orders.length} order{orders.length === 1 ? "" : "s"} in queue
          </Text>
        </Stack>
      ) : null}
    </Box>
  );
}
