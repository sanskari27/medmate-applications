import { Button, Text } from "@medmate/ui";
import { useListView } from "@/libs/hooks/useListView";
import { useLoad } from "@/libs/hooks/useLoad";
import { dayBeforePeriod, lastDays, periodUntil } from "@/libs/utils/audit/model";
import { displayDateTime, validDay } from "@/libs/utils/dateUtils";
import { useAppDispatch, useAppSelector } from "@/store";
import { fetchHistory, selectHistory } from "@/store/slices/audit";
import { AuditTable } from "../AuditTable";

const PAGE_SIZE = 25;

/** What staff changed on one record. The server reads three months at a time, so older ones follow. */
export function RecordHistory({ type, id }: { type: string; id: string }) {
  const dispatch = useAppDispatch();
  const history = useAppSelector(selectHistory);
  const view = useListView({ until: lastDays(1).to }, ["until"]);
  const today = lastDays(1).to;
  const until = validDay(view.filters.until, today);
  const days = periodUntil(until);
  const query = {
    ...days,
    recordType: type,
    recordId: id,
    page: view.page,
    size: PAGE_SIZE,
  };
  const reload = useLoad(() => dispatch(fetchHistory(query)), query);
  const latest = until === today;
  return (
    <AuditTable
      history
      state={history}
      arg={query}
      size={PAGE_SIZE}
      view={view}
      failed="Could not load the history"
      empty={{
        title: "No changes in this period",
        body: "Staff changed nothing on this record between these days. Older changes can exist.",
      }}
      onRefresh={reload}
      bulk={
        <div className="flex flex-wrap items-center gap-2 border-b border-line px-4 py-2">
          <Text className="mr-auto text-[13.5px] text-ink-2">
            {displayDateTime(days.from)} to {displayDateTime(days.to)}
          </Text>
          {latest ? null : (
            <Button
              type="button"
              size="sm"
              variant="ghost"
              onClick={() => view.set({ until: today })}
            >
              Newest changes
            </Button>
          )}
          <Button
            type="button"
            size="sm"
            variant="line"
            onClick={() => view.set({ until: dayBeforePeriod(days) })}
          >
            Older changes
          </Button>
        </div>
      }
    />
  );
}
