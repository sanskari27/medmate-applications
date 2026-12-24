import { useState } from "react";
import { type DataTableColumn, Text } from "@medmate/ui";
import { Age } from "@/components/molecules/Age";
import { FilterTabs, SearchField } from "@/components/molecules/Filters";
import { RecordLink } from "@/components/molecules/RecordLink";
import { StatusPill } from "@/components/molecules/StatusPill";
import { ListTable, Page } from "@/components/organisms";
import { useListView } from "@/libs/hooks/useListView";
import { QUEUE_REFRESH, useLoad } from "@/libs/hooks/useLoad";
import type { Cashout } from "@/libs/types/riderCash";
import { formatWhen, money } from "@/libs/utils/orders/model";
import { CASHOUT_TABS, cashoutView, referenceText, riderName } from "@/libs/utils/riderCash/model";
import { useAppDispatch, useAppSelector } from "@/store";
import { fetchCashouts, selectCashouts } from "@/store/slices/riderCash";

const PAGE_SIZE = 25;

const columns: DataTableColumn<Cashout>[] = [
  {
    key: "rider",
    header: "Cash-out of",
    render: (row) => <RecordLink to={`/cash-outs/${row.id}`}>{riderName(row)}</RecordLink>,
  },
  {
    key: "amount",
    header: "Amount",
    align: "right",
    cellClassName: "font-semibold whitespace-nowrap tabular-nums text-ink",
    render: (row) => money(row.amount),
  },
  { key: "state", header: "State", render: (row) => <StatusPill {...cashoutView(row)} /> },
  {
    key: "asked",
    header: "Asked for",
    render: (row) => (
      <>
        {row.status === "requested" ? <Age since={row.createdAt} /> : null}
        <time dateTime={row.createdAt} className="block text-[12.5px] whitespace-nowrap text-muted">
          {formatWhen(row.createdAt)}
        </time>
      </>
    ),
  },
  {
    key: "reference",
    header: "Reference",
    cellClassName: "break-words",
    render: (row) => referenceText(row) ?? "—",
  },
  {
    key: "paidOn",
    header: "Day at the bank",
    cellClassName: "whitespace-nowrap",
    render: (row) => (row.paidOn ? formatWhen(row.paidOn) : "—"),
  },
  {
    key: "by",
    header: "Last step by",
    render: (row) =>
      row.by ? (
        <>
          {row.by}
          <Text as="span" className="block text-[12.5px] whitespace-nowrap text-muted">
            {formatWhen(row.at)}
          </Text>
        </>
      ) : (
        "—"
      ),
  },
];

export function CashoutsPage() {
  const dispatch = useAppDispatch();
  const list = useAppSelector(selectCashouts);
  const view = useListView({ status: "requested" }, ["status"]);
  // A name or a reference can say who somebody is, so the text stays out of the page address.
  const [q, setQ] = useState("");
  const query = { ...view.filters, q, page: view.page, size: PAGE_SIZE };
  const reload = useLoad(() => dispatch(fetchCashouts(query)), query, QUEUE_REFRESH);

  return (
    <Page
      title="Cash-outs"
      sub="Riders who asked for the money in their wallet. Of the waiting ones, the longest wait comes first."
    >
      <ListTable
        noun={["cash-out", "cash-outs"]}
        state={list}
        arg={query}
        rows={(data) => data.cashouts}
        total={(data) => data.total}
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
        rowKey={(row) => row.id}
        rowTo={(row) => `/cash-outs/${row.id}`}
        failed="Could not load cash-outs"
        empty={
          view.filters.status === "requested"
            ? { title: "No cash-out is waiting", body: "A new request of a rider shows here." }
            : { title: "No cash-out here", body: "The other tabs show the other states." }
        }
        onRefresh={reload}
        tabs={
          <FilterTabs
            label="State"
            value={view.filters.status}
            options={CASHOUT_TABS}
            onChange={(status) => view.set({ status })}
          />
        }
        filters={
          <SearchField
            label="Search cash-outs"
            hint="Name of the rider, or any part of the reference"
            value={q}
            onSearch={(text) => {
              setQ(text);
              view.setPage(1);
            }}
          />
        }
      />
    </Page>
  );
}
