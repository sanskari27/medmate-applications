import { useEffect, useState, type ReactNode } from "react";
import { Box, Button, Heading, Text } from "@medmate/ui";
import { countLabel } from "@/libs/utils/countLabel";
import { problemMessage } from "@/libs/utils/problemMessage";
import { asyncView } from "@/libs/types/asyncState";
import { useAppDispatch, useAppSelector } from "@/store/hooks";
import { useAuthState } from "@/store/slices/auth";
import { loadDashboard, selectDashboard } from "@/store/slices/dashboard";
import {
  greeting,
  gross,
  inr,
  kolkataDate,
  margin,
  moneyNumber,
  percent,
  type DashboardBucket,
  type DashboardRange,
  type DashboardSnapshot,
} from "@/libs/utils/dashboardUtils/model";
import { HBar, PurchaseChart, SalesChart, Spark } from "./components/Charts";

const RANGES: { id: DashboardRange; label: string }[] = [
  { id: "7d", label: "7D" },
  { id: "30d", label: "30D" },
  { id: "12m", label: "12M" },
];

const EXPENSE_COLORS = [
  "var(--color-gold)",
  "var(--color-mid)",
  "var(--color-teal)",
  "var(--color-olive)",
  "var(--color-rose)",
  "var(--color-amber)",
];

export function DashboardPage() {
  const { session } = useAuthState();
  const [range, setRange] = useState<DashboardRange>("7d");
  const dispatch = useAppDispatch();
  const query = asyncView(useAppSelector(selectDashboard));
  useEffect(() => {
    void dispatch(loadDashboard(range));
  }, [dispatch, range]);
  const now = new Date();

  if (query.isLoading) return <Text className="text-[13.5px] text-muted">Loading dashboard</Text>;
  if (query.isError) {
    return (
      <Text className="text-[13.5px] font-bold text-rose" role="alert">
        {problemMessage(query.error, "Could not load dashboard")}
      </Text>
    );
  }
  if (!query.data)
    return <Text className="text-[13.5px] text-muted">The dashboard could not be loaded.</Text>;

  const view = query.data;
  const recent = view.recent ?? [];
  const topSellers = view.topSellers ?? [];
  const buckets = view.window.buckets ?? [];
  const expenseLines = view.window.expenseLines ?? [];
  const salesSeries = buckets.map((bucket) => moneyNumber(bucket.sales));
  const purchaseSeries = buckets.map((bucket) => moneyNumber(bucket.purchases));
  const windowGross = view.window.profit
    ? moneyNumber(view.window.profit.gross)
    : gross(view.window.sales);
  const windowNet = view.window.profit
    ? moneyNumber(view.window.profit.net)
    : windowGross - moneyNumber(view.window.expenses);
  const windowMargin = view.window.profit
    ? moneyNumber(view.window.profit.margin)
    : margin(view.window.sales);
  const billCount = buckets.reduce((sum, bucket) => sum + bucket.cashBills + bucket.udhaarBills, 0);
  const salesTotal = salesSeries.reduce((sum, value) => sum + value, 0);
  const cashTotal = buckets.reduce((sum, bucket) => sum + moneyNumber(bucket.cash), 0);
  const cashShare = salesTotal <= 0 ? 0 : (cashTotal / salesTotal) * 100;
  const sellerMax = Math.max(...topSellers.map((seller) => moneyNumber(seller.amount)), 1);
  const expenseMax = Math.max(...expenseLines.map((line) => moneyNumber(line.amount)), 1);
  const stockMax = Math.max(
    view.stock.low,
    view.stock.out,
    view.stock.expiring,
    view.stock.expired,
    1,
  );

  return (
    <Box className="mx-auto flex max-w-[1680px] flex-col gap-2">
      <Box className="flex flex-wrap items-end justify-between gap-4 rounded-lg border border-line bg-paper px-5 py-[18px] shadow-sm">
        <Box>
          <Heading level={2} className="text-[23px]">
            {greeting(now, session?.account.displayName ?? "")}
          </Heading>
          <Text className="mt-[5px] text-[13px] text-muted">
            {kolkataDate(now)} · {view.from} to {view.to}
          </Text>
          {view.disclaimer ? (
            <Text className="mt-2 text-[12.5px] text-muted">{view.disclaimer}</Text>
          ) : null}
        </Box>
        <Box className="flex flex-wrap gap-2" role="group" aria-label="Date range">
          {RANGES.map((item) => (
            <Button
              key={item.id}
              type="button"
              size="sm"
              variant={range === item.id ? "primary" : "ghost"}
              aria-pressed={range === item.id}
              onClick={() => setRange(item.id)}
            >
              {item.label}
            </Button>
          ))}
        </Box>
      </Box>

      <Box className="grid gap-2 sm:grid-cols-2 xl:grid-cols-4 2xl:grid-cols-8">
        <Stat
          label="Sales"
          value={inr(view.window.sales.inclusive)}
          hint={countLabel(view.window.sales.qty, "unit")}
          series={salesSeries}
        />
        <Stat
          label="Gross profit"
          value={inr(windowGross)}
          hint={percent(windowMargin)}
          series={salesSeries}
        />
        <Stat
          label="Net after expenses"
          value={inr(windowNet)}
          hint={`Expenses ${inr(view.window.expenses)}`}
        />
        <Stat
          label="Purchases"
          value={inr(view.window.purchases.total)}
          hint={countLabel(view.window.purchases.qty, "unit")}
          series={purchaseSeries}
        />
        <Stat
          label="Sales tax"
          value={inr(view.window.sales.tax)}
          hint={inr(view.window.sales.taxable)}
        />
        <Stat
          label="COGS"
          value={inr(view.window.sales.cogs)}
          hint={countLabel(billCount, "bill")}
        />
        <Stat label="Cash share" value={percent(cashShare)} hint={inr(cashTotal)} />
        <Stat
          label="Returns"
          value={inr(view.window.returns ?? "0.00")}
          hint={inr(view.today.averageBill ?? "0.00")}
        />
      </Box>

      <Box className="grid gap-2 xl:grid-cols-[1.4fr_1fr]">
        <Panel
          title="Sales and purchases"
          hint="Inclusive sales against purchase cost in this range"
        >
          <PurchaseChart
            buckets={buckets.map((bucket) => ({
              label: bucket.label,
              sales: moneyNumber(bucket.sales),
              purchases: moneyNumber(bucket.purchases),
            }))}
          />
        </Panel>
        <Panel title="Cash and udhaar" hint="Bill value by tender">
          <SalesChart
            kind="donut"
            format={inr}
            slices={tenderSlices(buckets)}
            buckets={tenderBuckets(buckets)}
          />
        </Panel>
      </Box>

      <Box className="grid gap-2 xl:grid-cols-[1.2fr_1fr_1fr]">
        <Panel title="Collections" hint="Payments and udhaar repayments in this range">
          <SalesChart kind="donut" format={inr} slices={collectionSlices(view)} buckets={[]} />
        </Panel>
        <Panel title="Expenses" hint="Largest categories in this range">
          {expenseLines.length === 0 ? (
            <Text className="text-[13px] text-muted">No expenses in this range</Text>
          ) : (
            expenseLines.map((line, index) => (
              <HBar
                key={line.category}
                label={line.category}
                right={inr(line.amount)}
                pct={(moneyNumber(line.amount) / expenseMax) * 100}
                color={EXPENSE_COLORS[index % EXPENSE_COLORS.length]}
              />
            ))
          )}
        </Panel>
        <Panel title="Top sellers" hint="Products by sale value">
          {topSellers.length === 0 ? (
            <Text className="text-[13px] text-muted">No sellers in this range</Text>
          ) : (
            topSellers.map((seller) => (
              <Box key={seller.name}>
                <HBar
                  label={seller.name}
                  right={inr(seller.amount)}
                  pct={(moneyNumber(seller.amount) / sellerMax) * 100}
                  color="var(--color-mid)"
                />
                <Text className="-mt-2 mb-2 text-[12px] text-muted">
                  {countLabel(seller.qty, "unit")}
                </Text>
              </Box>
            ))
          )}
        </Panel>
      </Box>

      <Panel title="Today" hint="Asia/Kolkata">
        <Box className="grid gap-3 sm:grid-cols-2 xl:grid-cols-4">
          <Mini
            label="Sales"
            value={inr(view.today.sales.inclusive)}
            hint={countLabel(view.today.sales.qty, "unit")}
          />
          <Mini label="Purchases" value={inr(view.today.purchases.total)} />
          <Mini label="Expenses" value={inr(view.today.expenses)} />
          <Mini label="COGS" value={inr(view.today.sales.cogs)} />
          <Mini label="Taxable sales" value={inr(view.today.sales.taxable)} />
          <Mini label="Sales tax" value={inr(view.today.sales.tax)} />
          <Mini label="Cash" value={inr(view.today.cash ?? "0.00")} />
          <Mini label="Udhaar" value={inr(view.today.udhaar ?? "0.00")} />
          <Mini label="Average bill" value={inr(view.today.averageBill ?? "0.00")} />
          <Mini label="Returns" value={inr(view.today.returns ?? view.window.returns ?? "0.00")} />
        </Box>
      </Panel>

      {view.month ? (
        <Panel title="This month" hint="Calendar month, independent of the range above">
          <Box className="grid gap-3 sm:grid-cols-3">
            <Mini label="Sales" value={inr(view.month.netSales)} />
            <Mini label="Purchases" value={inr(view.month.purchases)} />
            <Mini label="Expenses" value={inr(view.month.expenses)} />
          </Box>
        </Panel>
      ) : null}

      <Box className="grid gap-3 xl:grid-cols-2">
        <Panel title="Stock" hint="Products and batches that need a look">
          <Box className="grid gap-3 sm:grid-cols-2">
            <Meter
              label="Low stock"
              value={view.stock.low}
              max={stockMax}
              color="var(--color-amber)"
            />
            <Meter
              label="Out of stock"
              value={view.stock.out}
              max={stockMax}
              color="var(--color-rose)"
            />
            <Meter
              label="Expiring"
              value={view.stock.expiring}
              max={stockMax}
              color="var(--color-gold)"
            />
            <Meter
              label="Expired"
              value={view.stock.expired}
              max={stockMax}
              color="var(--color-ink-2)"
            />
          </Box>
        </Panel>
        <Panel title="Dues" hint="Still owed, not limited to this range">
          <Box className="grid gap-3 sm:grid-cols-2">
            <Mini label="Patient dues" value={inr(view.dues.patients)} />
            <Mini label="Distributor dues" value={inr(view.dues.distributors)} />
          </Box>
        </Panel>
      </Box>

      <Panel title="Recent bills" hint="Newest six invoices">
        {recent.length === 0 ? (
          <Text className="text-[13px] text-muted">No bills yet</Text>
        ) : (
          recent.map((bill) => (
            <Box
              key={bill.number}
              className="grid grid-cols-[1fr_auto] gap-2 border-b border-line py-3 last:border-b-0"
            >
              <Box>
                <Text className="text-[13.5px] font-semibold text-dark">{bill.number}</Text>
                <Text className="text-[12.5px] text-muted">
                  {bill.patient} · {bill.tender}
                </Text>
              </Box>
              <Text className="font-display text-[16px] font-extrabold text-dark tabular-nums">
                {inr(bill.payable)}
              </Text>
            </Box>
          ))
        )}
      </Panel>
    </Box>
  );
}

function tenderSlices(buckets: DashboardBucket[]) {
  const cash = buckets.reduce((sum, bucket) => sum + moneyNumber(bucket.cash), 0);
  const udhaar = buckets.reduce((sum, bucket) => sum + moneyNumber(bucket.udhaar), 0);
  return [
    { key: "cash", label: "Cash", color: "var(--color-gold)", amount: cash },
    { key: "udhaar", label: "Udhaar", color: "var(--color-mid)", amount: udhaar },
  ];
}

function tenderBuckets(buckets: DashboardBucket[]) {
  return buckets.map((bucket) => ({
    label: bucket.label,
    cash: moneyNumber(bucket.cash),
    credit: moneyNumber(bucket.udhaar),
  }));
}

function collectionSlices(view: DashboardSnapshot) {
  const collected = view.window.collected;
  if (!collected) return tenderSlices(view.window.buckets ?? []);
  return [
    { key: "cash", label: "Cash", color: "var(--color-gold)", amount: moneyNumber(collected.cash) },
    { key: "upi", label: "UPI", color: "var(--color-mid)", amount: moneyNumber(collected.upi) },
    { key: "card", label: "Card", color: "var(--color-teal)", amount: moneyNumber(collected.card) },
    {
      key: "other",
      label: "Other",
      color: "var(--color-olive)",
      amount: moneyNumber(collected.other),
    },
  ];
}

function Panel({ title, hint, children }: { title: string; hint: string; children: ReactNode }) {
  return (
    <Box className="rounded-lg border border-line bg-paper px-3 py-2.5 shadow-sm">
      <Heading level={3} className="text-[15px]">
        {title}
      </Heading>
      <Text className="mt-0.5 mb-3 text-[12px] text-muted">{hint}</Text>
      {children}
    </Box>
  );
}

function Stat({
  label,
  value,
  hint,
  series,
}: {
  label: string;
  value: string;
  hint: string;
  series?: number[];
}) {
  const points = series ?? [];
  return (
    <Box className="rounded-lg border border-line bg-paper px-4 py-3 shadow-sm">
      <Text className="text-xs font-bold tracking-[0.05em] text-muted uppercase">{label}</Text>
      <Text className="mt-0.5 font-display text-[18px] font-extrabold text-dark tabular-nums">
        {value}
      </Text>
      <Text className="text-[12px] text-muted">{hint}</Text>
      {points.length > 1 ? (
        <Box className="mt-2">
          <Spark data={points} />
        </Box>
      ) : null}
    </Box>
  );
}

function Mini({ label, value, hint }: { label: string; value: string; hint?: string }) {
  return (
    <Box>
      <Text className="text-xs font-bold tracking-[0.05em] text-muted uppercase">{label}</Text>
      <Text className="mt-[3px] font-display text-[18px] font-extrabold text-dark tabular-nums">
        {value}
      </Text>
      {hint ? <Text className="text-[12px] text-muted">{hint}</Text> : null}
    </Box>
  );
}

function Meter({
  label,
  value,
  max,
  color,
}: {
  label: string;
  value: number;
  max: number;
  color: string;
}) {
  return (
    <Box>
      <Box className="mb-1 flex items-baseline justify-between gap-2">
        <Text className="text-xs font-bold tracking-[0.05em] text-muted uppercase">{label}</Text>
        <Text className="font-display text-[18px] font-extrabold text-dark tabular-nums">
          {value}
        </Text>
      </Box>
      <Box className="h-2 overflow-hidden rounded-full bg-wash">
        <Box
          className="h-full rounded-full"
          style={{ width: `${(value / max) * 100}%`, background: color }}
        />
      </Box>
    </Box>
  );
}
