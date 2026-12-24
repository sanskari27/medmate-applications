import { useEffect, useState } from "react";
import { Button, type DataTableColumn, Text } from "@medmate/ui";
import { ActionDialog } from "@/components/molecules/ActionDialog";
import { FilterTabs, SearchField } from "@/components/molecules/Filters";
import { partsColumns } from "@/components/molecules/partsColumns";
import { PlainTable } from "@/components/molecules/PlainTable";
import { RecordLink } from "@/components/molecules/RecordLink";
import { Section } from "@/components/molecules/Section";
import { StatusPill } from "@/components/molecules/StatusPill";
import { ListTable, Page } from "@/components/organisms";
import { useAction } from "@/libs/hooks/useAction";
import { useAsked } from "@/libs/hooks/useAsked";
import { useListView } from "@/libs/hooks/useListView";
import { useLoad } from "@/libs/hooks/useLoad";
import { argKey } from "@/libs/types/asyncState";
import type { DueShop, Prepared } from "@/libs/types/payouts";
import { limitText } from "@/libs/utils/approvals/model";
import { downloadCsv } from "@/libs/utils/downloadCsv";
import { formatWhen, money } from "@/libs/utils/orders/model";
import { bankView, canPrepare, ordersFile, shopName } from "@/libs/utils/payouts/model";
import { personalProblem } from "@/libs/utils/personSearch";
import { sumRupees } from "@/libs/utils/rupees";
import { payoutsService } from "@/services/payouts";
import { useAppDispatch, useAppSelector } from "@/store";
import { useCan } from "@/store/slices/auth";
import { fetchDue, selectDue } from "@/store/slices/payouts";

const PAGE_SIZE = 25;
const SHOWS = [
  { value: "", label: "All with open money" },
  { value: "ready", label: "Can be paid" },
  { value: "owes", label: "Owe MedMate" },
];

const NOTHING = "No payment was prepared. The table says why for each pharmacy.";

function countLabel(count: number) {
  return `${count} ${count === 1 ? "payment" : "payments"}`;
}

function State({ row }: { row: DueShop }) {
  return (
    <div className="grid justify-items-start gap-1">
      <StatusPill {...bankView(row.bank)} />
      {row.onHold ? <StatusPill tone="bad" label="Pharmacy on hold" /> : null}
      {row.owesSince ? (
        <Text className="text-[12.5px] text-rose-ink">
          Owes {money(row.owes)} since {formatWhen(row.owesSince)}
        </Text>
      ) : null}
    </div>
  );
}

/** What came of each chosen pharmacy. One that could not be prepared does not stop the others. */
function Results({ rows }: { rows: Prepared[] }) {
  return (
    <Section title="Prepared just now" flush>
      <PlainTable
        caption="Prepared just now"
        columns={[
          {
            key: "pharmacy",
            header: "Pharmacy",
            render: (row) => shopName(row.pharmacy),
          },
          {
            key: "total",
            header: "Payment",
            align: "right",
            cellClassName: "whitespace-nowrap tabular-nums",
            render: (row) => money(row.total),
          },
          {
            key: "next",
            header: "Next step",
            render: (row) =>
              row.paymentId ? (
                <>
                  <RecordLink to={`/payouts/payments/${row.paymentId}`}>Open payment</RecordLink>
                  {row.approval
                    ? " An admin must approve it before it can be sent."
                    : " It can be sent now."}
                </>
              ) : (
                <span className="text-rose-ink">{row.problem}</span>
              ),
          },
        ]}
        rows={rows}
        rowKey={(row) => row.pharmacyId}
      />
    </Section>
  );
}

export function PayoutsPage() {
  const payer = useCan()("payouts:act");
  const dispatch = useAppDispatch();
  const list = useAppSelector(selectDue);
  const view = useListView({ q: "", show: "" }, ["show"]);
  const query = { ...view.filters, page: view.page, size: PAGE_SIZE };
  const key = argKey(query);
  const reload = useLoad(() => dispatch(fetchDue(query)), query);

  const work = useAction("Could not prepare these payments. Check the list before you try again.");
  const csv = useAction("Could not export the orders");
  const [selected, setSelected] = useState<string[]>([]);
  const [made, setMade] = useState<Prepared[]>([]);
  // Also after Back, which changes the address without a press on this page.
  useEffect(() => setSelected([]), [key]);

  const ready = (list.data?.rows ?? []).filter(canPrepare);
  // Only rows on the screen are prepared, so the total always matches what staff see.
  const chosen = ready.filter((row) => selected.includes(row.pharmacyId));
  const total = money(sumRupees(chosen.map((row) => row.toPay)));
  const all = ready.length > 0 && chosen.length === ready.length;
  const refused = made.length > 0 && made.every((row) => !row.paymentId);
  const { asked, ask, close, problem } = useAsked<true>(work, () =>
    chosen.map((row) => [row.pharmacyId, row.toPay]),
  );

  async function prepare() {
    const done = await work.run(
      async () => {
        try {
          const rows = await payoutsService.prepare(
            Object.fromEntries(chosen.map((row) => [row.pharmacyId, row.toPay])),
          );
          setMade(rows);
          return rows.filter((row) => row.paymentId).length;
        } finally {
          await dispatch(fetchDue(query));
        }
      },
      (count) => (count ? `${countLabel(count)} prepared.` : ""),
    );
    if (!done) return;
    close();
    setSelected([]);
  }

  function exportOrders() {
    void csv.run(async () => {
      downloadCsv(ordersFile("due"), await payoutsService.ordersCsv({ status: "due" }));
    });
  }

  const columns: DataTableColumn<DueShop>[] = [
    {
      key: "pharmacy",
      // The box stands in the first column, so that the pharmacy still names the row.
      header: payer ? (
        <span className="inline-flex items-center gap-2">
          <input
            type="checkbox"
            aria-label="Choose all pharmacies that can be paid"
            checked={all}
            disabled={ready.length === 0}
            onChange={() => setSelected(all ? [] : ready.map((row) => row.pharmacyId))}
          />
          Pharmacy
        </span>
      ) : (
        "Pharmacy"
      ),
      cellClassName: "min-w-[200px]",
      render: (row) => (
        <span className="inline-flex items-start gap-2">
          {payer ? (
            <input
              type="checkbox"
              className="mt-1"
              aria-label={`Choose ${shopName(row.pharmacy)}, ${money(row.toPay)}`}
              checked={chosen.includes(row)}
              disabled={!canPrepare(row)}
              onChange={() =>
                setSelected(
                  selected.includes(row.pharmacyId)
                    ? selected.filter((id) => id !== row.pharmacyId)
                    : [...selected, row.pharmacyId],
                )
              }
            />
          ) : null}
          <RecordLink to={`/payouts/shops/${row.pharmacyId}`}>{shopName(row.pharmacy)}</RecordLink>
        </span>
      ),
    },
    {
      key: "toPay",
      header: "To pay now",
      align: "right",
      cellClassName: "whitespace-nowrap font-semibold tabular-nums text-ink",
      render: (row) => (
        <>
          {money(row.toPay)}
          {Number(row.toPay) !== 0 && !canPrepare(row) ? (
            <Text className="text-[12.5px] font-normal text-muted">
              {Number(row.toPay) < 0 ? "Must be covered first" : "Not before the bank details"}
            </Text>
          ) : null}
        </>
      ),
    },
    { key: "bank", header: "Bank details", render: (row) => <State row={row} /> },
    {
      key: "waiting",
      header: "In the waiting time",
      align: "right",
      cellClassName: "whitespace-nowrap tabular-nums",
      render: (row) => money(row.waiting),
    },
    {
      key: "held",
      header: "On hold",
      align: "right",
      cellClassName: "whitespace-nowrap tabular-nums",
      render: (row) => money(row.held),
    },
    {
      key: "orders",
      header: "Orders",
      align: "right",
      cellClassName: "tabular-nums",
      render: (row) => row.orders,
    },
    ...partsColumns<DueShop>((row) => row.parts, "All open money"),
  ];

  return (
    <Page
      title="Payouts"
      sub={`What MedMate owes each pharmacy for delivered online orders.${
        list.data ? ` An order can be paid ${list.data.waitDays} days after its delivery.` : ""
      }`}
      notice={work.notice}
      // Two different actions, so one problem does not hide the other.
      error={[problem ?? (refused ? NOTHING : null), csv.error].filter(Boolean).join(" ")}
      actions={
        <Button type="button" variant="line" disabled={csv.busy} onClick={exportOrders}>
          Export orders that can be paid or wait
        </Button>
      }
    >
      {made.length > 0 ? <Results rows={made} /> : null}
      <ListTable
        noun={["pharmacy", "pharmacies"]}
        state={list}
        arg={query}
        rows={(data) => data.rows}
        total={(data) => data.total}
        size={PAGE_SIZE}
        view={view}
        columns={columns}
        rowKey={(row) => row.pharmacyId}
        failed="Could not load payouts"
        empty={{
          title: "Nothing is open",
          body: "A delivered online order adds an amount here.",
        }}
        onRefresh={reload}
        tabs={
          <FilterTabs
            label="Pharmacies"
            value={view.filters.show}
            options={SHOWS}
            onChange={(show) => view.set({ show })}
          />
        }
        filters={
          <SearchField
            label="Search pharmacies"
            hint="Name of the pharmacy"
            value={view.filters.q}
            check={personalProblem}
            onSearch={(q) => view.set({ q })}
          />
        }
        bulk={
          list.data ? (
            <div className="flex flex-wrap items-center gap-3 border-b border-line px-4 py-3">
              <Text className="mr-auto text-[13.5px] text-ink-2">
                All pharmacies that can be paid now{" "}
                <b className="tabular-nums">{money(list.data.toPay)}</b>
              </Text>
              {chosen.length > 0 ? (
                <>
                  <Text className="text-[13.5px] font-bold text-ink">
                    {`${chosen.length} chosen · ${total}`}
                  </Text>
                  <Button type="button" onClick={() => ask(true)}>
                    Prepare payments
                  </Button>
                </>
              ) : null}
            </div>
          ) : null
        }
      />
      {asked ? (
        <ActionDialog
          title={`Prepare ${countLabel(chosen.length)}?`}
          confirm="Prepare payments"
          busy={work.busy}
          error={work.error}
          onClose={close}
          onConfirm={() => void prepare()}
        >
          <p className="m-0">
            {total} in total. Each pharmacy gets a payment of its own with a fixed amount. No money
            leaves MedMate yet. A payment of more than {limitText(list.data!.onePerson)} goes to an
            admin first.
          </p>
          <ul className="m-0 grid list-none gap-1 p-0">
            {chosen.map((row) => (
              <li key={row.pharmacyId}>
                {shopName(row.pharmacy)} <b className="tabular-nums">{money(row.toPay)}</b>
              </li>
            ))}
          </ul>
        </ActionDialog>
      ) : null}
    </Page>
  );
}
