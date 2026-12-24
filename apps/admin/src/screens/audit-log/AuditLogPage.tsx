import { FilterDays, FilterSelect, SearchField } from "@/components/molecules/Filters";
import { AuditTable, Page } from "@/components/organisms";
import { useListView } from "@/libs/hooks/useListView";
import { useLoad } from "@/libs/hooks/useLoad";
import {
  ACTION_OPTIONS,
  lastDays,
  MARK_OPTIONS,
  MAX_DAYS,
  periodOf,
  RECORD_OPTIONS,
} from "@/libs/utils/audit/model";
import { personalProblem } from "@/libs/utils/personSearch";
import { useAppDispatch, useAppSelector } from "@/store";
import { fetchAudit, selectAudit } from "@/store/slices/audit";

const PAGE_SIZE = 25;

export function AuditLogPage() {
  const dispatch = useAppDispatch();
  const list = useAppSelector(selectAudit);
  const view = useListView({
    ...lastDays(30),
    person: "",
    action: "",
    recordType: "",
    recordId: "",
    mark: "",
  });
  const { filters } = view;
  const days = periodOf(filters);
  const query = { ...filters, ...days, page: view.page, size: PAGE_SIZE };
  const reload = useLoad(() => dispatch(fetchAudit(query)), query);

  return (
    <Page title="Audit log" sub="Every change by MedMate staff, the newest first.">
      <AuditTable
        state={list}
        arg={query}
        size={PAGE_SIZE}
        view={view}
        failed="Could not load the audit log"
        empty={{
          title: "No changes in the last 30 days",
          body: "Choose earlier days to see older changes.",
        }}
        onRefresh={reload}
        filters={
          <>
            <SearchField
              label="Person"
              hint="Name or account id"
              value={filters.person}
              check={personalProblem}
              onSearch={(person) => view.set({ person })}
            />
            <SearchField
              label="Record id"
              hint="Full id of the record"
              value={filters.recordId}
              check={personalProblem}
              onSearch={(recordId) => view.set({ recordId })}
            />
            <FilterDays {...days} limit={MAX_DAYS} onChange={view.set} />
            <FilterSelect
              label="Action"
              value={filters.action}
              options={ACTION_OPTIONS}
              onChange={(action) => view.set({ action })}
            />
            <FilterSelect
              label="Record"
              value={filters.recordType}
              options={RECORD_OPTIONS}
              onChange={(recordType) => view.set({ recordType })}
            />
            <FilterSelect
              label="Mark"
              value={filters.mark}
              options={MARK_OPTIONS}
              onChange={(mark) => view.set({ mark })}
            />
          </>
        }
      />
    </Page>
  );
}
