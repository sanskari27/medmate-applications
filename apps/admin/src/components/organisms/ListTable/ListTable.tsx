import { useRef, type ReactNode } from "react";
import { useLocation, useNavigate } from "react-router-dom";
import { Button, type DataTableColumn, Text } from "@medmate/ui";
import { EmptyState } from "@/components/molecules/EmptyState";
import { Freshness } from "@/components/molecules/Freshness";
import { PageBar } from "@/components/molecules/PageBar";
import { Loaded } from "@/components/molecules/PageStates";
import { PlainTable } from "@/components/molecules/PlainTable";
import type { ListView } from "@/libs/hooks/useListView";
import type { AsyncState } from "@/libs/types/asyncState";

/**
 * The list pattern: tabs, filters, true total, "Updated", table, page control, and every state.
 * For a queue, load with `useLoad(load, query, QUEUE_REFRESH)` and add an age column.
 */
export function ListTable<Row, Data>({
  noun,
  state,
  arg,
  rows,
  total,
  size,
  columns,
  rowKey,
  rowTo,
  empty,
  nothing,
  failed,
  onRefresh,
  view,
  tabs,
  filters,
  bulk,
}: {
  /** One and many, for example ["order", "orders"]. */
  noun: readonly [string, string];
  state: AsyncState<Data>;
  /** The argument that `state` was asked with. */
  arg?: unknown;
  rows: (data: Data) => Row[];
  /** The true number of rows. Leave it out only when the server sends every row. */
  total?: (data: Data) => number;
  /** Rows on one page, for a list with pages. */
  size?: number;
  /** The first column names the row. Give it the `RecordLink`. */
  columns: DataTableColumn<Row>[];
  rowKey: (row: Row) => string;
  /** What a click on the row opens. The link in the first column opens the same. */
  rowTo?: (row: Row) => string | undefined;
  empty: { title: string; body: ReactNode; action?: ReactNode };
  /** Why these filters find nothing, when the page knows it. */
  nothing?: string;
  failed: string;
  onRefresh: () => void;
  view?: Pick<ListView, "page" | "changed" | "setPage" | "clear">;
  /** `FilterTabs` for the main split. */
  tabs?: ReactNode;
  /** `SearchField` and `FilterSelect` elements. */
  filters?: ReactNode;
  /** What can be done with the selected rows, or a sum over the list. */
  bulk?: ReactNode;
}) {
  const navigate = useNavigate();
  const { pathname, search } = useLocation();
  const fields = useRef<HTMLDivElement>(null);

  function clear() {
    view!.clear();
    // Text typed just before must not be searched after the clear.
    for (const form of fields.current!.querySelectorAll("form")) form.reset();
  }

  function emptyState(count: number) {
    if (count > 0) {
      return (
        <EmptyState
          title="This page is empty"
          body={`The list became shorter. It has ${count} ${count === 1 ? noun[0] : noun[1]} now.`}
          action={
            <Button type="button" variant="line" onClick={() => view?.setPage(1)}>
              Go to page 1
            </Button>
          }
        />
      );
    }
    if (view?.changed) {
      return (
        <EmptyState
          title={nothing ?? `No ${noun[1]} match these filters`}
          body="Check the search text, or clear the filters."
          action={
            <Button type="button" variant="line" onClick={clear}>
              Clear filters
            </Button>
          }
        />
      );
    }
    return <EmptyState {...empty} />;
  }

  return (
    <div className="min-w-0 overflow-hidden rounded-md border border-line bg-paper">
      {tabs ? <div className="border-b border-line">{tabs}</div> : null}
      {filters ? (
        // Enter on a search that did not change comes up to here.
        <div
          ref={fields}
          onSubmit={() => onRefresh()}
          className="flex flex-wrap items-start gap-3 border-b border-line px-4 py-3"
        >
          {filters}
          {view?.changed ? (
            <Button type="button" variant="ghost" className="h-9 self-end" onClick={clear}>
              Clear filters
            </Button>
          ) : null}
        </div>
      ) : null}
      {bulk}
      <Loaded
        state={state}
        arg={arg}
        keep
        loading={`Loading ${noun[1]}`}
        failed={failed}
        onRetry={onRefresh}
      >
        {(data) => {
          const page = rows(data);
          const count = total?.(data) ?? page.length;
          return (
            <>
              <div className="flex min-h-11 items-center justify-between gap-3 px-4 py-1.5">
                <Text className="text-[13px] font-semibold tabular-nums text-ink-2">
                  {count} {count === 1 ? noun[0] : noun[1]}
                </Text>
                <Freshness state={state} onRefresh={onRefresh} />
              </div>
              {page.length === 0 ? (
                <div className="border-t border-line">{emptyState(count)}</div>
              ) : (
                <PlainTable
                  caption={noun[1]}
                  columns={columns}
                  rows={page}
                  rowKey={rowKey}
                  rowInteractive={(row) => rowTo?.(row) !== undefined}
                  onRowActivate={
                    rowTo &&
                    ((row) => navigate(rowTo(row)!, { state: { from: pathname + search } }))
                  }
                />
              )}
              {view && size ? (
                <PageBar page={view.page} size={size} total={count} onPage={view.setPage} />
              ) : null}
            </>
          );
        }}
      </Loaded>
    </div>
  );
}
