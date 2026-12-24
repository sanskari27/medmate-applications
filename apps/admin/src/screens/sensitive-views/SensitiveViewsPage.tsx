import { personalProblem } from "@/libs/utils/personSearch";
import type { DataTableColumn } from "@medmate/ui";
import { FilterDays, FilterSelect, SearchField } from "@/components/molecules/Filters";
import { RecordLink } from "@/components/molecules/RecordLink";
import { StatusPill } from "@/components/molecules/StatusPill";
import { ListTable, Page } from "@/components/organisms";
import { useListView } from "@/libs/hooks/useListView";
import { useLoad } from "@/libs/hooks/useLoad";
import { argKey, type AsyncState } from "@/libs/types/asyncState";
import type { SensitiveView, SensitiveViewPage } from "@/libs/types/audit";
import {
  KIND_OPTIONS,
  kindLabel,
  lastDays,
  MAX_DAYS,
  periodOf,
  viewDetail,
  viewTarget,
} from "@/libs/utils/audit/model";
import { displayDateTime } from "@/libs/utils/dateUtils";
import { useAppDispatch, useAppSelector } from "@/store";
import { fetchSensitiveViews, selectSensitiveViews } from "@/store/slices/audit";
import { isSubject, useSubjectSearch } from "./useSubjectSearch";

const PAGE_SIZE = 25;

/** What was open. It is a link when that record has a page. */
function Opened({ view }: { view: SensitiveView }) {
  const target = viewTarget(view);
  const label = kindLabel(view.kind);
  const detail = viewDetail(view);
  return (
    <>
      {target ? (
        <RecordLink to={target.to} right={target.right}>
          {label}
        </RecordLink>
      ) : (
        label
      )}
      {detail ? <span className="block text-[12.5px] text-muted">{detail}</span> : null}
    </>
  );
}

const columns: DataTableColumn<SensitiveView>[] = [
  { key: "opened", header: "Opened", render: (view) => <Opened view={view} /> },
  {
    key: "person",
    header: "Seen by",
    render: (view) => (
      <>
        {view.person ?? "No name"}
        {view.refused ? (
          <span className="mt-1 block">
            <StatusPill tone="bad" label="Refused" />
          </span>
        ) : null}
      </>
    ),
  },
  {
    key: "subject",
    header: "About",
    render: (view) => (
      <span title={view.subjectId ?? undefined}>
        {view.subject ?? (view.subjectId ? "No name" : "—")}
      </span>
    ),
  },
  {
    key: "at",
    header: "Time",
    cellClassName: "whitespace-nowrap",
    render: (view) => <time dateTime={view.at}>{displayDateTime(view.at)}</time>,
  },
  {
    key: "reason",
    header: "Reason",
    cellClassName: "min-w-[200px] break-words",
    render: (view) => view.reason || "—",
  },
];

/** A number without an account is an empty list. Only a search that broke is an error. */
function withoutRows(
  { error, nobody }: { error: string; nobody: boolean },
  busy: boolean,
): AsyncState<SensitiveViewPage> {
  if (nobody) {
    const data = { rows: [], page: 1, size: PAGE_SIZE, total: 0 };
    return { data, status: "succeeded", error: null, key: argKey(undefined) };
  }
  return { data: null, status: busy ? "loading" : "failed", error };
}

export function SensitiveViewsPage() {
  const dispatch = useAppDispatch();
  const list = useAppSelector(selectSensitiveViews);
  const view = useListView({ ...lastDays(30), subject: "", person: "", kind: "" });
  const { filters } = view;
  const days = periodOf(filters);
  const query = { ...filters, ...days, page: view.page, size: PAGE_SIZE };
  const reload = useLoad(() => dispatch(fetchSensitiveViews(query)), query);
  const about = useSubjectSearch(filters.subject, (subject) => view.set({ subject }));
  const { failed } = about;

  return (
    <Page
      title="Sensitive views"
      sub="Who opened prescriptions, identity papers and full numbers. Reading this list is stored too."
    >
      <ListTable
        noun={["view", "views"]}
        // The rows on screen belong to the person before, not to the number that was typed.
        state={failed ? withoutRows(failed, about.busy) : list}
        arg={failed ? undefined : query}
        rows={(data) => data.rows}
        total={(data) => data.total}
        size={PAGE_SIZE}
        view={{
          ...view,
          changed: view.changed || failed !== null,
          clear: () => {
            about.forget();
            view.clear();
          },
        }}
        nothing={failed?.error}
        columns={columns}
        rowKey={(row) => row.id}
        failed="Could not load the views"
        empty={{
          title: "No views in the last 30 days",
          body: "Choose earlier days to see older views.",
        }}
        onRefresh={failed ? () => void about.search(failed.text) : reload}
        filters={
          <>
            <SearchField
              label="About"
              hint="Full phone number or account id"
              value={about.value}
              check={(text) =>
                isSubject(text) ? null : "Type the full phone number or an account id."
              }
              onSearch={(text) => void about.search(text)}
            />
            <SearchField
              label="Seen by"
              hint="Name or account id"
              value={filters.person}
              check={personalProblem}
              onSearch={(person) => view.set({ person })}
            />
            <FilterDays {...days} limit={MAX_DAYS} onChange={view.set} />
            <FilterSelect
              label="Opened"
              value={filters.kind}
              options={KIND_OPTIONS}
              onChange={(kind) => view.set({ kind })}
            />
          </>
        }
      />
    </Page>
  );
}
