import type { DataTableColumn } from "@medmate/ui";
import { Age } from "@/components/molecules/Age";
import { FilterTabs } from "@/components/molecules/Filters";
import { RecordLink } from "@/components/molecules/RecordLink";
import { StatusPill } from "@/components/molecules/StatusPill";
import { ListTable, Page } from "@/components/organisms";
import { useListView } from "@/libs/hooks/useListView";
import { QUEUE_REFRESH, useLoad } from "@/libs/hooks/useLoad";
import type { MedicineRequestSummary, RequestStatus } from "@/libs/types/medicineRequests";
import {
  formatWhen,
  prescriptionNeedLabel,
  statusLabel,
  statusTone,
  timingLabel,
} from "@/libs/utils/medicineRequests/model";
import { useAppDispatch, useAppSelector } from "@/store";
import { fetchMedicineRequests, selectMedicineRequests } from "@/store/slices/medicineRequests";

const PAGE_SIZE = 25;

type Status = RequestStatus | "all";

const TABS: { value: Status; label: string }[] = [
  { value: "pending", label: "Pending" },
  { value: "completed", label: "Completed" },
  { value: "rejected", label: "Rejected" },
  { value: "all", label: "All" },
];

const columns: DataTableColumn<MedicineRequestSummary>[] = [
  {
    key: "medicine",
    header: "Medicine",
    render: (row) => <RecordLink to={`/medicine-requests/${row.id}`}>{row.name}</RecordLink>,
  },
  { key: "customer", header: "Customer", render: (row) => row.customerPhone },
  {
    key: "status",
    header: "Status",
    render: (row) => <StatusPill tone={statusTone(row.status)} label={statusLabel(row.status)} />,
  },
  {
    key: "age",
    header: "Waiting for",
    render: (row) => (row.status === "pending" ? <Age since={row.createdAt} /> : "—"),
  },
  { key: "need", header: "Need", render: (row) => prescriptionNeedLabel(row.prescription) },
  { key: "timing", header: "Timing", render: (row) => timingLabel(row.timing) },
  {
    key: "qty",
    header: "Qty",
    align: "right",
    cellClassName: "tabular-nums",
    render: (row) => row.qty,
  },
  {
    key: "requested",
    header: "Requested",
    cellClassName: "whitespace-nowrap",
    render: (row) => <time dateTime={row.createdAt}>{formatWhen(row.createdAt)}</time>,
  },
];

export function MedicineRequestsPage() {
  const dispatch = useAppDispatch();
  const list = useAppSelector(selectMedicineRequests);
  const view = useListView({ status: "pending" as Status }, ["status"]);
  const { status } = view.filters;
  const query = { page: view.page, size: PAGE_SIZE, status };
  const reload = useLoad(() => dispatch(fetchMedicineRequests(query)), query, QUEUE_REFRESH);

  return (
    <Page
      title="Medicine requests"
      sub="Customers ask MedMate to source a medicine. Attach a stocked medicine or reject the request."
    >
      <ListTable
        noun={["request", "requests"]}
        state={list}
        arg={query}
        rows={(data) => data.requests}
        total={(data) => data.total}
        size={PAGE_SIZE}
        view={view}
        columns={columns}
        rowKey={(row) => row.id}
        rowTo={(row) => `/medicine-requests/${row.id}`}
        failed="Could not load requests"
        empty={
          status === "pending"
            ? { title: "No requests are waiting", body: "A new request of a customer shows here." }
            : { title: "No requests here", body: "Choose another status to see more." }
        }
        onRefresh={reload}
        tabs={
          <FilterTabs
            label="Request status"
            value={status}
            options={TABS}
            onChange={(next) => view.set({ status: next })}
          />
        }
      />
    </Page>
  );
}
