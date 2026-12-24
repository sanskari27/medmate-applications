import type { DataTableColumn } from "@medmate/ui";
import { Text } from "@medmate/ui";
import { Age } from "@/components/molecules/Age";
import { FilterTabs } from "@/components/molecules/Filters";
import { RecordLink } from "@/components/molecules/RecordLink";
import { StatusPill } from "@/components/molecules/StatusPill";
import { ListTable, Page } from "@/components/organisms";
import { useListView } from "@/libs/hooks/useListView";
import { QUEUE_REFRESH, useLoad } from "@/libs/hooks/useLoad";
import type { OrderPrescriptionFilter, StaffOrder } from "@/libs/types/orderPrescriptions";
import {
  deliveryLabel,
  filterLabel,
  formatWhen,
  money,
  paymentLabel,
  statusLabel,
  statusTone,
} from "@/libs/utils/orderPrescriptions/model";
import { useAppDispatch, useAppSelector } from "@/store";
import {
  fetchOrderPrescriptions,
  selectOrderPrescriptions,
} from "@/store/slices/orderPrescriptions";

const PAGE_SIZE = 25;

const TABS = (["pending", "forwarded", "rejected", "all"] as const).map((value) => ({
  value,
  label: filterLabel(value),
}));

const columns: DataTableColumn<StaffOrder>[] = [
  {
    key: "customer",
    header: "Customer",
    render: (row) => {
      const name = row.customer?.displayName ?? row.address?.receiverName;
      return (
        <>
          <RecordLink to={`/order-prescriptions/${row.id}`}>
            {row.customer?.phone ?? row.address?.receiverPhone ?? "Unknown customer"}
          </RecordLink>
          {name ? <Text className="text-[12.5px] text-muted">{name}</Text> : null}
        </>
      );
    },
  },
  {
    key: "status",
    header: "Status",
    render: (row) => <StatusPill tone={statusTone(row.status)} label={statusLabel(row.status)} />,
  },
  {
    key: "age",
    header: "Waiting for",
    render: (row) => (row.status === "PRESCRIPTION_PENDING" ? <Age since={row.createdAt} /> : "—"),
  },
  {
    key: "placed",
    header: "Placed",
    cellClassName: "whitespace-nowrap",
    render: (row) => <time dateTime={row.createdAt}>{formatWhen(row.createdAt)}</time>,
  },
  {
    key: "prescription",
    header: "Prescription",
    cellClassName: "max-w-[220px] truncate",
    render: (row) =>
      row.prescriptionFileName ? (
        <span title={row.prescriptionFileName}>{row.prescriptionFileName}</span>
      ) : (
        "No file"
      ),
  },
  { key: "delivery", header: "Delivery", render: (row) => deliveryLabel(row.deliveryType) },
  { key: "payment", header: "Payment", render: (row) => paymentLabel(row.paymentMethod) },
  {
    key: "items",
    header: "Items",
    align: "right",
    cellClassName: "tabular-nums",
    render: (row) => row.lines.length,
  },
  {
    key: "payable",
    header: "Payable",
    align: "right",
    cellClassName: "whitespace-nowrap tabular-nums",
    render: (row) => money(row.payable),
  },
];

export function OrderPrescriptionsPage() {
  const dispatch = useAppDispatch();
  const list = useAppSelector(selectOrderPrescriptions);
  const view = useListView({ status: "pending" as OrderPrescriptionFilter }, ["status"]);
  const { status } = view.filters;
  const query = { page: view.page, size: PAGE_SIZE, status };
  const reload = useLoad(() => dispatch(fetchOrderPrescriptions(query)), query, QUEUE_REFRESH);

  return (
    <Page
      title="Order prescriptions"
      sub="Review prescriptions on placed orders before forwarding to pharmacies."
    >
      <ListTable
        noun={["order", "orders"]}
        state={list}
        arg={query}
        rows={(data) => data.orders}
        total={(data) => data.total}
        size={PAGE_SIZE}
        view={view}
        columns={columns}
        rowKey={(row) => row.id}
        rowTo={(row) => `/order-prescriptions/${row.id}`}
        failed="Could not load order prescriptions"
        empty={{
          title:
            status === "pending"
              ? "No order prescriptions are waiting"
              : "No order prescriptions here",
          body: "Orders with prescription medicines appear here after checkout.",
        }}
        onRefresh={reload}
        tabs={
          <FilterTabs
            label="Order prescription status"
            value={status}
            options={TABS}
            onChange={(next) => view.set({ status: next })}
          />
        }
      />
    </Page>
  );
}
