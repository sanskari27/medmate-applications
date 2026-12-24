import { FilterTabs } from "@/components/molecules/Filters";
import { ListTable, Page } from "@/components/organisms";
import { useListView } from "@/libs/hooks/useListView";
import { QUEUE_REFRESH, useLoad } from "@/libs/hooks/useLoad";
import type { OrderListQuery, OrderStatusFilter } from "@/libs/types/orders";
import { localInputToIso, ORDER_STATUSES, statusLabel } from "@/libs/utils/orders/model";
import { useAppDispatch, useAppSelector } from "@/store";
import { fetchOrders, selectOrders } from "@/store/slices/orders";
import { NO_FILTERS, OrderFilters } from "./components/OrderFilters";
import { orderColumns } from "./components/orderColumns";

const PAGE_SIZE = 25;

export function OrdersPage() {
  const dispatch = useAppDispatch();
  const list = useAppSelector(selectOrders);
  const view = useListView(NO_FILTERS, ["status", "sort"]);
  const { from, to, ...filters } = view.filters;
  const query = {
    ...filters,
    page: view.page,
    size: PAGE_SIZE,
    from: localInputToIso(from),
    to: localInputToIso(to),
  } as OrderListQuery;
  const stuck = filters.status === "STUCK";
  const reload = useLoad(
    () => dispatch(fetchOrders(query)),
    query,
    stuck ? QUEUE_REFRESH : undefined,
  );
  const counts = list.data?.counts;

  function pickStatus(status: OrderStatusFilter) {
    // The order that waited longest needs help first.
    if (status === "STUCK") view.set({ status, sort: "oldest" });
    else view.set(stuck ? { status, sort: "newest" } : { status });
  }

  return (
    <Page title="Orders" sub="Every customer order, from payment to delivery.">
      <ListTable
        noun={["order", "orders"]}
        state={list}
        arg={query}
        rows={(data) => data.orders}
        total={(data) => data.total}
        size={PAGE_SIZE}
        view={view}
        columns={orderColumns(stuck)}
        rowKey={(row) => row.id}
        rowTo={(row) => `/orders/${row.id}`}
        failed="Could not load orders"
        empty={
          filters.status
            ? { title: "No orders here", body: "Choose another status to see more." }
            : { title: "No orders yet", body: "A new order shows here when a customer places it." }
        }
        onRefresh={reload}
        tabs={
          <FilterTabs<OrderStatusFilter>
            label="Order status"
            value={filters.status}
            options={[
              { value: "", label: "All" },
              { value: "STUCK", label: "Stuck" },
              ...ORDER_STATUSES.map((value) => ({
                value,
                label: statusLabel(value),
                count: counts && (counts[value] ?? 0),
              })),
            ]}
            onChange={pickStatus}
          />
        }
        filters={<OrderFilters view={view} />}
      />
    </Page>
  );
}
