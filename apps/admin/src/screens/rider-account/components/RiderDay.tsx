import { useState } from "react";
import { type DataTableColumn, Text } from "@medmate/ui";
import { FilterDay } from "@/components/molecules/Filters";
import { Loaded } from "@/components/molecules/PageStates";
import { PlainTable } from "@/components/molecules/PlainTable";
import { RecordLink } from "@/components/molecules/RecordLink";
import { FactList, Section } from "@/components/molecules/Section";
import { cashoutColumns } from "@/components/organisms";
import { useListView } from "@/libs/hooks/useListView";
import { useLoad } from "@/libs/hooks/useLoad";
import type { RiderStatement } from "@/libs/types/riderCash";
import { isoToKolkataInput, validDay } from "@/libs/utils/dateUtils";
import { formatWhen, money, shortId } from "@/libs/utils/orders/model";
import { signed } from "@/libs/utils/riderCash/model";
import { useAppDispatch, useAppSelector } from "@/store";
import { fetchRiderStatement, selectRiderStatement } from "@/store/slices/riderCash";
import { cashColumnsFor } from "./cashColumns";

const amount = "whitespace-nowrap tabular-nums text-ink";

const creditColumns: DataTableColumn<RiderStatement["credits"][number]>[] = [
  { key: "at", header: "Date", render: (row) => formatWhen(row.at) },
  {
    key: "what",
    header: "What",
    render: (row) => (
      <>
        {row.kind === "earn" ? "Pay for the delivery" : "Bonus with the delivery"}{" "}
        <RecordLink to={`/orders/${row.orderId}`} right="orders:read" className="font-mono">
          {shortId(row.orderId)}
        </RecordLink>
      </>
    ),
  },
  {
    key: "amount",
    header: "Amount",
    align: "right",
    cellClassName: amount,
    render: (row) => money(row.amount),
  },
];

/** 13 rule 8: the money of one rider on one day in India. */
export function RiderDay({ accountId }: { accountId: string }) {
  const dispatch = useAppDispatch();
  const statement = useAppSelector(selectRiderStatement);
  const view = useListView({ day: "" });
  const [today] = useState(() => isoToKolkataInput(new Date().toISOString()).slice(0, 10));
  const query = { accountId, day: validDay(view.filters.day, today) };
  const reload = useLoad(() => dispatch(fetchRiderStatement(query)), query);
  return (
    <>
      <div className="flex flex-wrap items-end gap-3">
        <FilterDay label="Day" value={query.day} required onChange={(day) => view.set({ day })} />
        <Text className="self-center text-[12.5px] text-muted">
          From midnight to midnight in India. Only cash-outs that were marked as paid on this day
          count as paid out.
        </Text>
      </div>
      <Loaded
        state={statement}
        arg={query}
        loading="Loading statement"
        failed="Could not load the statement"
        onRetry={reload}
      >
        {(data) => <Paper data={data} />}
      </Loaded>
    </>
  );
}

function Paper({ data }: { data: RiderStatement }) {
  const tables = data.credits.length + data.cashouts.length + data.cash.length;
  return (
    <div className="grid grid-cols-[minmax(0,1fr)] gap-4">
      <Section title="The rider's own money">
        <FactList
          columns={4}
          items={[
            ["Pay", money(data.pay)],
            ["Bonus", money(data.bonus)],
            ["Paid out", money(data.paidOut)],
            ["Paid, then returned", money(data.returned)],
          ]}
        />
      </Section>
      <Section title="MedMate's cash">
        <FactList
          columns={4}
          items={[
            ["Collected", money(data.collected)],
            ["Deposited", money(data.deposited)],
            ["Missing", money(data.shortage)],
            ["Repaid", money(data.repaid)],
            ["Corrections of the cash", signed(data.correctedHeld)],
            ["Corrections of the debt", signed(data.correctedOwed)],
            ["Holds at the end of the day", money(data.heldAfter)],
            ["Owes at the end of the day", money(data.owedAfter)],
          ]}
        />
      </Section>
      {tables === 0 ? (
        <Text className="text-[13.5px] text-muted">Nothing moved on this day.</Text>
      ) : null}
      {data.credits.length > 0 ? (
        <Section title="Pay and bonus" flush>
          <PlainTable
            caption="Pay and bonus"
            columns={creditColumns}
            rows={data.credits}
            rowKey={(row) => row.kind + row.orderId}
          />
        </Section>
      ) : null}
      {data.cashouts.length > 0 ? (
        <Section title="Cash-outs" flush>
          <PlainTable
            caption="Cash-outs"
            columns={cashoutColumns}
            rows={data.cashouts}
            rowKey={(row) => row.id}
          />
        </Section>
      ) : null}
      {data.cash.length > 0 ? (
        <Section title="Cash entries" flush>
          <PlainTable
            caption="Cash entries"
            columns={cashColumnsFor(data.cash)}
            rows={data.cash}
            rowKey={(row) => row.id}
          />
        </Section>
      ) : null}
    </div>
  );
}
