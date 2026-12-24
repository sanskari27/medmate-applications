import { useState } from "react";
import { type DataTableColumn, Text } from "@medmate/ui";
import { Age } from "@/components/molecules/Age";
import { FilterTabs, SearchField } from "@/components/molecules/Filters";
import { RecordLink } from "@/components/molecules/RecordLink";
import { StatusPill } from "@/components/molecules/StatusPill";
import { ListTable, Page } from "@/components/organisms";
import { useListView } from "@/libs/hooks/useListView";
import { useLoad } from "@/libs/hooks/useLoad";
import type { CashHolding } from "@/libs/types/riderCash";
import { formatWhen, money } from "@/libs/utils/orders/model";
import { riderName } from "@/libs/utils/riderCash/model";
import { useAppDispatch, useAppSelector } from "@/store";
import { fetchCashHeld, selectCashHeld } from "@/store/slices/riderCash";

const PAGE_SIZE = 25;
const amount = "font-semibold whitespace-nowrap tabular-nums text-ink";

const columns: DataTableColumn<CashHolding>[] = [
  {
    key: "rider",
    header: "Rider",
    render: (row) => (
      <>
        <RecordLink to={`/rider-cash/${row.accountId}`}>{riderName(row)}</RecordLink>
        <span className="block text-[12.5px] text-muted">{row.phone}</span>
      </>
    ),
  },
  {
    key: "held",
    header: "Cash held",
    align: "right",
    cellClassName: amount,
    render: (row) => money(row.held),
  },
  {
    key: "owed",
    header: "Owes MedMate",
    align: "right",
    cellClassName: amount,
    render: (row) => money(row.owed),
  },
  {
    key: "oldest",
    header: "Oldest collection",
    render: (row) => <Age since={row.oldestAt} />,
  },
  {
    key: "deposit",
    header: "Last deposit",
    cellClassName: "whitespace-nowrap",
    render: (row) => (row.lastDepositAt ? formatWhen(row.lastDepositAt) : "Never"),
  },
  {
    key: "state",
    header: "State",
    render: (row) =>
      row.late ? (
        <StatusPill tone="bad" label="Late deposit" />
      ) : row.oldestAt ? (
        <StatusPill tone="info" label="Holds cash" />
      ) : (
        <StatusPill tone="warn" label="Owes money" />
      ),
  },
];

export function RiderCashPage() {
  const dispatch = useAppDispatch();
  const list = useAppSelector(selectCashHeld);
  const view = useListView({ show: "" }, ["show"]);
  // A name of a person stays out of the page address.
  const [q, setQ] = useState("");
  const query = { ...view.filters, q, page: view.page, size: PAGE_SIZE };
  const reload = useLoad(() => dispatch(fetchCashHeld(query)), query);
  const data = list.data;

  return (
    <Page
      title="Rider cash"
      sub="Cash that riders collected from customers and did not hand in yet. Open a rider to record a deposit."
    >
      <ListTable
        noun={["rider", "riders"]}
        state={list}
        arg={query}
        rows={(page) => page.riders}
        total={(page) => page.total}
        size={PAGE_SIZE}
        view={{
          page: view.page,
          setPage: view.setPage,
          changed: q !== "",
          clear: () => {
            setQ("");
            view.clear();
          },
        }}
        columns={columns}
        rowKey={(row) => row.accountId}
        rowTo={(row) => `/rider-cash/${row.accountId}`}
        failed="Could not load the cash riders hold"
        empty={
          view.filters.show
            ? { title: "No deposit is late", body: "Every rider handed in the cash in time." }
            : {
                title: "No rider holds cash",
                body: "A rider shows here after a cash on delivery order.",
              }
        }
        onRefresh={reload}
        tabs={
          <FilterTabs
            label="Riders"
            value={view.filters.show}
            options={[
              { value: "", label: "All with cash or debt" },
              { value: "late", label: "Late deposits", count: data?.late },
            ]}
            onChange={(show) => view.set({ show })}
          />
        }
        filters={
          <SearchField
            label="Search riders"
            hint="Name of the rider"
            value={q}
            onSearch={(text) => {
              setQ(text);
              view.setPage(1);
            }}
          />
        }
        bulk={
          data ? (
            <Text className="border-b border-line px-4 py-3 text-[13.5px] text-ink-2">
              All riders hold <b className="tabular-nums">{money(data.held)}</b> and owe{" "}
              <b className="tabular-nums">{money(data.owed)}</b>. A deposit is late when the oldest
              collection waits for more than {data.lateHours} hours. Deposits settle the oldest
              collections first.
            </Text>
          ) : null
        }
      />
    </Page>
  );
}
