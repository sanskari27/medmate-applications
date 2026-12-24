import { Button, type DataTableColumn, Text } from "@medmate/ui";
import { FilterDays, FilterSelect } from "@/components/molecules/Filters";
import { Notice } from "@/components/molecules/Notice";
import { partsColumns } from "@/components/molecules/partsColumns";
import { RecordLink } from "@/components/molecules/RecordLink";
import { StatusPill } from "@/components/molecules/StatusPill";
import { ListTable } from "@/components/organisms";
import { useAction } from "@/libs/hooks/useAction";
import { useListView } from "@/libs/hooks/useListView";
import { useLoad } from "@/libs/hooks/useLoad";
import type { OrderRow } from "@/libs/types/payouts";
import { validDay } from "@/libs/utils/dateUtils";
import { downloadCsv } from "@/libs/utils/downloadCsv";
import { formatWhen, money, shortId } from "@/libs/utils/orders/model";
import { orderView, ordersFile } from "@/libs/utils/payouts/model";
import { payoutsService } from "@/services/payouts";
import { useAppDispatch, useAppSelector } from "@/store";
import { fetchShopOrders, selectShopOrders } from "@/store/slices/payouts";

const PAGE_SIZE = 25;

const columns: DataTableColumn<OrderRow>[] = [
  {
    key: "order",
    header: "Order",
    render: (row) => (
      <RecordLink to={`/payouts/shops/${row.pharmacyId}/orders/${row.id}`} className="font-mono">
        {shortId(row.orderId)}
      </RecordLink>
    ),
  },
  {
    key: "delivered",
    header: "Delivered",
    cellClassName: "whitespace-nowrap",
    render: (row) => <time dateTime={row.deliveredAt}>{formatWhen(row.deliveredAt)}</time>,
  },
  {
    key: "state",
    header: "State",
    render: (row) => (
      <>
        <StatusPill {...orderView(row.state)} />
        {row.state === "waiting" ? (
          <Text className="mt-0.5 text-[12.5px] text-muted">
            Can be paid from {formatWhen(row.payableFrom)}
          </Text>
        ) : null}
        {row.paymentId ? (
          <Text className="mt-0.5 text-[12.5px]">
            <RecordLink to={`/payouts/payments/${row.paymentId}`}>Open payment</RecordLink>
          </Text>
        ) : null}
        {Number(row.later) === 0 ? null : (
          <Text className="mt-0.5 text-[12.5px] text-muted">
            {money(row.later)} is settled in another payment
          </Text>
        )}
      </>
    ),
  },
  ...partsColumns<OrderRow>((row) => row.parts),
];

export function ShopOrders({ pharmacyId }: { pharmacyId: string }) {
  const dispatch = useAppDispatch();
  const list = useAppSelector(selectShopOrders);
  const view = useListView({ status: "", from: "", to: "" });
  const filters = {
    pharmacyId,
    status: view.filters.status,
    from: validDay(view.filters.from, ""),
    to: validDay(view.filters.to, ""),
  };
  const query = { ...filters, page: view.page, size: PAGE_SIZE };
  const reload = useLoad(() => dispatch(fetchShopOrders(query)), query);
  const csv = useAction("Could not export the orders");

  return (
    <>
      {csv.error ? <Notice tone="bad">{csv.error}</Notice> : null}
      <ListTable
        noun={["order", "orders"]}
        state={list}
        arg={query}
        rows={(data) => data.rows}
        total={(data) => data.total}
        size={PAGE_SIZE}
        view={view}
        columns={columns}
        rowKey={(row) => row.id}
        failed="Could not load the orders"
        empty={{ title: "No order yet", body: "A delivered online order shows here." }}
        onRefresh={reload}
        filters={
          <>
            <FilterSelect
              label="Status"
              value={filters.status}
              options={[
                ["", "Any status"],
                ["due", "Can be paid or waits"],
                ["unpaid", "Not paid"],
                ["paid", "Paid"],
              ]}
              onChange={(status) => view.set({ status })}
            />
            <FilterDays from={filters.from} to={filters.to} onChange={view.set} />
            <Button
              type="button"
              variant="line"
              className="ml-auto h-9 self-end"
              disabled={csv.busy}
              onClick={() =>
                void csv.run(async () => {
                  downloadCsv(ordersFile(filters.status), await payoutsService.ordersCsv(filters));
                })
              }
            >
              Export CSV
            </Button>
          </>
        }
      />
    </>
  );
}
