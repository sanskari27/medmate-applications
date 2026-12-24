import type { DataTableColumn } from "@medmate/ui";
import { Age } from "@/components/molecules/Age";
import { RecordLink } from "@/components/molecules/RecordLink";
import { StatusPill } from "@/components/molecules/StatusPill";
import { ListTable, Page } from "@/components/organisms";
import { useListView } from "@/libs/hooks/useListView";
import { QUEUE_REFRESH, useLoad } from "@/libs/hooks/useLoad";
import type { ApplicationSummary } from "@/libs/types/reviews";
import { formatWhen, stageLabel, statusTone } from "@/libs/utils/reviews/reviewModel";
import { useAppDispatch, useAppSelector } from "@/store";
import { fetchApplications, selectApplications } from "@/store/slices/reviews";

const PAGE_SIZE = 25;

const columns: DataTableColumn<ApplicationSummary>[] = [
  {
    key: "name",
    header: "Pharmacy",
    render: (row) => (
      <span className="flex flex-wrap items-center gap-2">
        <RecordLink
          to={`/reviews/${row.pharmacyId}`}
          aria-label={row.live ? `${row.name}. Live, recheck` : row.name}
        >
          {row.name}
        </RecordLink>
        {row.live ? <StatusPill tone="warn" label="Live, recheck" /> : null}
      </span>
    ),
  },
  {
    key: "stage",
    header: "Stage",
    render: (row) => <StatusPill tone={statusTone(row.status)} label={stageLabel(row.status)} />,
  },
  { key: "age", header: "Waiting for", render: (row) => <Age since={row.submittedAt} /> },
  {
    key: "submitted",
    header: "Submitted",
    cellClassName: "whitespace-nowrap",
    render: (row) =>
      row.submittedAt ? <time dateTime={row.submittedAt}>{formatWhen(row.submittedAt)}</time> : "—",
  },
  { key: "phone", header: "Phone", cellClassName: "whitespace-nowrap", render: (row) => row.phone },
];

export function ReviewsPage() {
  const dispatch = useAppDispatch();
  const list = useAppSelector(selectApplications);
  const view = useListView({});
  const query = { page: view.page, size: PAGE_SIZE };
  const reload = useLoad(() => dispatch(fetchApplications(query)), query, QUEUE_REFRESH);

  return (
    <Page title="Applications" sub="Pharmacies that wait for a review, oldest first.">
      <ListTable
        noun={["application", "applications"]}
        state={list}
        arg={query}
        rows={(data) => data.applications ?? []}
        total={(data) => data.total}
        size={PAGE_SIZE}
        view={view}
        columns={columns}
        rowKey={(row) => row.pharmacyId}
        rowTo={(row) => `/reviews/${row.pharmacyId}`}
        failed="Could not load applications"
        empty={{
          title: "No applications are waiting for review.",
          body: "Submitted pharmacies show up here while a decision is still open.",
        }}
        onRefresh={reload}
      />
    </Page>
  );
}
