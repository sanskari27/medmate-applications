import type { DataTableColumn } from "@medmate/ui";
import { Age } from "@/components/molecules/Age";
import { FilterTabs } from "@/components/molecules/Filters";
import { RecordLink } from "@/components/molecules/RecordLink";
import { StatusPill } from "@/components/molecules/StatusPill";
import { ListTable, Page } from "@/components/organisms";
import { useListView } from "@/libs/hooks/useListView";
import { QUEUE_REFRESH, useLoad } from "@/libs/hooks/useLoad";
import type { PrescriptionStatus, PrescriptionSummary } from "@/libs/types/prescriptions";
import { formatWhen, statusLabel, statusTone } from "@/libs/utils/prescriptions/model";
import { useAppDispatch, useAppSelector } from "@/store";
import { fetchPrescriptions, selectPrescriptions } from "@/store/slices/prescriptions";

const PAGE_SIZE = 25;

type Status = PrescriptionStatus | "all";

const TABS: { value: Status; label: string }[] = [
  { value: "pending", label: "Pending" },
  { value: "approved", label: "Approved" },
  { value: "rejected", label: "Rejected" },
  { value: "all", label: "All" },
];

const columns: DataTableColumn<PrescriptionSummary>[] = [
  {
    key: "customer",
    header: "Customer",
    render: (row) => <RecordLink to={`/prescriptions/${row.id}`}>{row.customerPhone}</RecordLink>,
  },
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
  {
    key: "uploaded",
    header: "Uploaded",
    cellClassName: "whitespace-nowrap",
    render: (row) => <time dateTime={row.createdAt}>{formatWhen(row.createdAt)}</time>,
  },
  {
    key: "file",
    header: "File",
    cellClassName: "max-w-[320px] truncate",
    render: (row) => <span title={row.fileName}>{row.fileName}</span>,
  },
];

export function PrescriptionsPage() {
  const dispatch = useAppDispatch();
  const list = useAppSelector(selectPrescriptions);
  const view = useListView({ status: "pending" as Status }, ["status"]);
  const { status } = view.filters;
  const query = { page: view.page, size: PAGE_SIZE, status };
  const reload = useLoad(() => dispatch(fetchPrescriptions(query)), query, QUEUE_REFRESH);

  return (
    <Page
      title="Prescription uploads"
      sub="Customers upload a PDF or photo. Approve the medicines that they may order."
    >
      <ListTable
        noun={["prescription", "prescriptions"]}
        state={list}
        arg={query}
        rows={(data) => data.uploads}
        total={(data) => data.total}
        size={PAGE_SIZE}
        view={view}
        columns={columns}
        rowKey={(row) => row.id}
        rowTo={(row) => `/prescriptions/${row.id}`}
        failed="Could not load prescriptions"
        empty={
          status === "pending"
            ? {
                title: "No prescription is waiting",
                body: "A new upload of a customer shows here.",
              }
            : { title: "No prescriptions here", body: "Choose another status to see more." }
        }
        onRefresh={reload}
        tabs={
          <FilterTabs
            label="Prescription status"
            value={status}
            options={TABS}
            onChange={(next) => view.set({ status: next })}
          />
        }
      />
    </Page>
  );
}
