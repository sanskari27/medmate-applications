import { Button, type DataTableColumn, Text } from "@medmate/ui";
import { FilterDays } from "@/components/molecules/Filters";
import { Notice } from "@/components/molecules/Notice";
import { Loaded } from "@/components/molecules/PageStates";
import { PlainTable } from "@/components/molecules/PlainTable";
import { RecordLink } from "@/components/molecules/RecordLink";
import { FactList, Section } from "@/components/molecules/Section";
import { useAction } from "@/libs/hooks/useAction";
import { useListView } from "@/libs/hooks/useListView";
import { useLoad } from "@/libs/hooks/useLoad";
import type { Movement, Statement } from "@/libs/types/payouts";
import { validDay } from "@/libs/utils/dateUtils";
import { downloadCsv } from "@/libs/utils/downloadCsv";
import { formatWhen, money, shortId } from "@/libs/utils/orders/model";
import { movementLabel, shopName } from "@/libs/utils/payouts/model";
import { payoutsService } from "@/services/payouts";
import { useAppDispatch, useAppSelector } from "@/store";
import { fetchStatement, selectStatement } from "@/store/slices/payouts";

const number = "whitespace-nowrap tabular-nums";

const columns: DataTableColumn<Movement>[] = [
  {
    key: "at",
    header: "Date",
    cellClassName: "whitespace-nowrap",
    render: (row) => <time dateTime={row.at}>{formatWhen(row.at)}</time>,
  },
  {
    key: "what",
    header: "What",
    cellClassName: "min-w-[220px]",
    render: (row) => (
      <>
        {movementLabel(row.kind)}{" "}
        {row.orderId ? (
          <RecordLink to={`/orders/${row.orderId}`} right="orders:read" className="font-mono">
            {shortId(row.orderId)}
          </RecordLink>
        ) : (
          <RecordLink to={`/payouts/payments/${row.paymentId}`}>
            {row.reference ?? "Open payment"}
          </RecordLink>
        )}
        {row.reason ? <Text className="text-[12.5px] text-muted">{row.reason}</Text> : null}
      </>
    ),
  },
  {
    key: "amount",
    header: "Amount",
    align: "right",
    cellClassName: number,
    render: (row) => money(row.parts.amount),
  },
  {
    key: "balance",
    header: "Balance",
    align: "right",
    cellClassName: `${number} font-semibold text-ink`,
    render: (row) => money(row.balance),
  },
];

function Paper({ data }: { data: Statement }) {
  return (
    // Only this part goes on paper, see `globals.css`.
    <div data-print className="grid gap-4">
      <Section
        title={`Statement of ${shopName(data.pharmacy)}, ${formatWhen(data.from)} to ${formatWhen(data.to)}`}
        flush
      >
        <div className="p-4">
          <FactList
            columns={2}
            items={[
              ["Opening balance", money(data.opening)],
              ["Closing balance", money(data.closing)],
            ]}
          />
        </div>
        {data.movements.length > 0 ? (
          <PlainTable
            caption="Movements"
            columns={columns}
            rows={data.movements}
            rowKey={(row) => row.id}
          />
        ) : (
          <Text className="px-4 pb-4 text-[13.5px] text-muted">Nothing moved in this period.</Text>
        )}
      </Section>
      <Section title="Taxes">
        <FactList
          columns={3}
          items={data.taxes.map((tax) => [
            tax.name,
            tax.amount ? money(tax.amount) : "Not calculated",
          ])}
        />
      </Section>
    </div>
  );
}

export function ShopStatement({ pharmacyId }: { pharmacyId: string }) {
  const dispatch = useAppDispatch();
  const statement = useAppSelector(selectStatement);
  const view = useListView({ from: "", to: "" });
  const query = {
    pharmacyId,
    from: validDay(view.filters.from, ""),
    to: validDay(view.filters.to, ""),
  };
  const reload = useLoad(() => dispatch(fetchStatement(query)), query);
  const csv = useAction("Could not export the statement");
  return (
    <>
      <div className="flex flex-wrap items-end gap-3">
        <FilterDays from={query.from} to={query.to} onChange={view.set} />
        <Text className="self-center text-[12.5px] text-muted">
          Without days: this month until today. The pharmacy reads the same numbers.
        </Text>
        <div className="ml-auto flex gap-2">
          <Button
            type="button"
            variant="line"
            disabled={csv.busy}
            onClick={() =>
              void csv.run(async () => {
                downloadCsv("statement.csv", await payoutsService.statementCsv(query));
              })
            }
          >
            Export CSV
          </Button>
          <Button type="button" variant="line" onClick={() => window.print()}>
            Print
          </Button>
        </div>
      </div>
      {csv.error ? <Notice tone="bad">{csv.error}</Notice> : null}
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
