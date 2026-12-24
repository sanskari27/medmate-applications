import { FilterTabs } from "@/components/molecules/Filters";
import { ListTable, Page, requestColumns } from "@/components/organisms";
import { useListView } from "@/libs/hooks/useListView";
import { QUEUE_REFRESH, useLoad } from "@/libs/hooks/useLoad";
import type { ApprovalState } from "@/libs/types/approvals";
import { STATE_TABS } from "@/libs/utils/approvals/model";
import { useAppDispatch, useAppSelector } from "@/store";
import {
  fetchApprovals,
  fetchMyRequests,
  selectApprovals,
  selectMyRequests,
} from "@/store/slices/approvals";

const PAGE_SIZE = 25;

const TEXTS = {
  all: {
    title: "Approvals",
    sub: "Actions that need a second person.",
    empty: { title: "Nothing waits for approval", body: "A new request shows here." },
  },
  mine: {
    title: "My requests",
    sub: "What you sent for approval, and what became of it.",
    empty: {
      title: "You have asked for nothing yet",
      body: "An action that needs a second person shows here after you send it for approval.",
    },
  },
};

/** The queue of every request for an admin, or with `mine` the requests of the signed-in person. */
export function RequestsPage({ mine = false }: { mine?: boolean }) {
  const dispatch = useAppDispatch();
  const list = useAppSelector(mine ? selectMyRequests : selectApprovals);
  const view = useListView({ state: (mine ? "all" : "waiting") as ApprovalState | "all" }, [
    "state",
  ]);
  const { state } = view.filters;
  const query = { page: view.page, size: PAGE_SIZE, state: state === "all" ? "" : state } as const;
  const reload = useLoad(
    () => dispatch(mine ? fetchMyRequests(query) : fetchApprovals(query)),
    query,
    QUEUE_REFRESH,
  );
  const { title, sub, empty } = TEXTS[mine ? "mine" : "all"];
  return (
    <Page
      title={title}
      sub={
        list.data
          ? `${sub} A request that nobody decides expires after ${list.data.expiresAfter} hours.`
          : sub
      }
    >
      <ListTable
        noun={["request", "requests"]}
        state={list}
        arg={query}
        rows={(data) => data.rows}
        total={(data) => data.total}
        size={PAGE_SIZE}
        view={view}
        columns={requestColumns(mine)}
        rowKey={(row) => row.id}
        rowTo={(row) => `/approvals/${row.id}`}
        failed="Could not load the requests"
        empty={
          state === (mine ? "all" : "waiting")
            ? empty
            : { title: "No requests here", body: "Choose another state to see more." }
        }
        onRefresh={reload}
        tabs={
          <FilterTabs
            label="Request state"
            value={state}
            options={STATE_TABS}
            onChange={(next) => view.set({ state: next })}
          />
        }
      />
    </Page>
  );
}
