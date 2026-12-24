import type { DataTableColumn } from "@medmate/ui";
import { Age } from "@/components/molecules/Age";
import { FilterTabs } from "@/components/molecules/Filters";
import { RecordLink } from "@/components/molecules/RecordLink";
import { StatusPill } from "@/components/molecules/StatusPill";
import { ListTable, Page } from "@/components/organisms";
import { useListView } from "@/libs/hooks/useListView";
import { QUEUE_REFRESH, useLoad } from "@/libs/hooks/useLoad";
import { formatWhen } from "@/libs/utils/orders/model";
import {
  caseParty,
  caseRows,
  caseTotal,
  statusLabel,
  statusTone,
  type CaseQuery,
  type SupportCase,
} from "@/libs/utils/support/model";
import { useAppDispatch, useAppSelector } from "@/store";
import { fetchCases, selectCases, useSupportStream } from "@/store/slices/support";

const PAGE_SIZE = 25;
const STATUSES = ["waiting", "open", "resolved"] as const;

function columns(waiting: boolean): DataTableColumn<SupportCase>[] {
  return [
    {
      key: "case",
      header: "Case",
      render: (row) => (
        <>
          <RecordLink to={`/support/cases/${row.id}`}>{row.subject}</RecordLink>
          <div className="mt-0.5 text-[12.5px] text-muted">{row.ticketNumber}</div>
        </>
      ),
    },
    {
      key: "from",
      header: "From",
      render: (row) =>
        row.pharmacyId ? (
          <RecordLink to={`/pharmacies/${row.pharmacyId}`} right="pharmacies:read">
            {caseParty(row)}
          </RecordLink>
        ) : (
          caseParty(row)
        ),
    },
    { key: "category", header: "Category", render: (row) => row.category },
    {
      key: "status",
      header: "Status",
      render: (row) => <StatusPill tone={statusTone(row.status)} label={statusLabel(row.status)} />,
    },
    {
      key: "assignee",
      header: "Assigned to",
      render: (row) => row.assigneeName || "Unassigned",
    },
    waiting
      ? { key: "age", header: "Waiting for", render: (row) => <Age since={row.createdAt} /> }
      : {
          key: "opened",
          header: "Opened",
          cellClassName: "whitespace-nowrap",
          render: (row) => <time dateTime={row.createdAt}>{formatWhen(row.createdAt)}</time>,
        },
  ];
}

export function SupportPage() {
  const dispatch = useAppDispatch();
  const cases = useAppSelector(selectCases);
  const view = useListView({ status: "waiting" }, ["status"]);
  const query = { page: view.page, size: PAGE_SIZE, status: view.filters.status } as CaseQuery;
  const reload = useLoad(() => dispatch(fetchCases(query)), query, QUEUE_REFRESH);
  useSupportStream(reload);
  const waiting = query.status === "waiting";

  return (
    <Page title="Cases" sub="Questions and problems from pharmacies and customers.">
      <ListTable
        noun={["case", "cases"]}
        state={cases}
        arg={query}
        rows={caseRows}
        total={caseTotal}
        size={PAGE_SIZE}
        view={view}
        columns={columns(waiting)}
        rowKey={(row) => row.id}
        rowTo={(row) => `/support/cases/${row.id}`}
        failed="Could not load cases"
        empty={
          waiting
            ? { title: "No case is waiting", body: "Every case has a person who works on it." }
            : { title: "No cases here", body: "Choose another status to see more cases." }
        }
        onRefresh={reload}
        tabs={
          <FilterTabs
            label="Case status"
            value={view.filters.status}
            options={[
              ...STATUSES.map((value) => ({ value: value as string, label: statusLabel(value) })),
              { value: "all", label: "All" },
            ]}
            onChange={(status) => view.set({ status })}
          />
        }
      />
    </Page>
  );
}
