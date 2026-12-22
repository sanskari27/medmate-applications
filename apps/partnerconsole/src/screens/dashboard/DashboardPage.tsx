import { useEffect, useState, type ReactNode } from "react";
import { Link } from "react-router-dom";
import { Box, FitText, Heading, Text } from "@medmate/ui";
import { IconArrowRight, IconBox, IconCash, IconChart, IconReceipt } from "@/components/atoms/Icon";
import { DateRangePicker } from "@/components/molecules/DateRangePicker/DateRangePicker";
import { StatStrip } from "@/components/molecules/StatStrip/StatStrip";
import { TonePill } from "@/components/molecules/TonePill/TonePill";
import { countLabel } from "@/libs/utils/countLabel";
import { kolkataDay } from "@/libs/utils/dateUtils";
import { problemMessage } from "@/libs/utils/problemMessage";
import { asyncView } from "@/libs/types/asyncState";
import { cn } from "@/libs/utils/className";
import { useAppDispatch, useAppSelector } from "@/store/hooks";
import { useAuthState } from "@/store/slices/auth";
import { loadDashboard, selectDashboard } from "@/store/slices/dashboard";
import {
  DASHBOARD_PRESETS,
  dashboardWindow,
  greeting,
  gross,
  inr,
  margin,
  moneyNumber,
  payLabel,
  percent,
  type DashboardRange,
  type DashboardSnapshot,
} from "@/libs/utils/dashboardUtils/model";
import { HBar, PurchaseChart, SalesChart, Spark } from "./components/Charts";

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
  const today = kolkataDay();
  const [preset, setPreset] = useState<DashboardRange>("7d");
  const [customFrom, setCustomFrom] = useState("");
  const [customTo, setCustomTo] = useState("");
  const dispatch = useAppDispatch();
  const query = asyncView(useAppSelector(selectDashboard));
  const selected =
    preset === "custom" ? { from: customFrom, to: customTo } : dashboardWindow(preset, today);
  const canLoad = Boolean(selected.from && selected.to && selected.from <= selected.to);
  useEffect(() => {
    if (!canLoad) return;
    void dispatch(loadDashboard({ range: preset, from: selected.from, to: selected.to }));
  }, [canLoad, dispatch, preset, selected.from, selected.to]);
  const now = new Date();

  if (query.isLoading) return <Text className="text-sm text-muted">Loading dashboard</Text>;
  if (query.isError) {
    return (
      <Text className="text-sm font-bold text-rose" role="alert">
        {problemMessage(query.error, "Could not load dashboard")}
      </Text>
    );
  }
  if (!query.data)
    return <Text className="text-sm text-muted">The dashboard could not be loaded.</Text>;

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
  const collectedTotal =
    moneyNumber(view.window.collected.cash) +
    moneyNumber(view.window.collected.upi) +
    moneyNumber(view.window.collected.card) +
    moneyNumber(view.window.collected.other) +
    moneyNumber(view.window.collected.udhaar);

  return (
    <Box className="mx-auto flex max-w-[1680px] flex-col gap-5">
      <Box className="flex flex-wrap items-center justify-between gap-4">
        <Heading level={2} className="text-2xl">
          {greeting(now, session?.account.displayName ?? "")}
        </Heading>
        <Box className="ml-auto flex flex-wrap items-center gap-2">
          <DateRangePicker
            label="Dashboard period"
            value={preset}
            from={selected.from}
            to={selected.to}
            choices={DASHBOARD_PRESETS.map((item) =>
              item.key === "custom" ? item : { ...item, ...dashboardWindow(item.key, today) },
            )}
            onChoice={(next) => setPreset(next as DashboardRange)}
            onFrom={setCustomFrom}
            onTo={setCustomTo}
          />
          {canLoad ? null : <Text className="text-13 text-muted">Pick a start and end date</Text>}
        </Box>
      </Box>

      <Box className="rounded-xl border border-line bg-wash-2 p-4 shadow-sm">
        <SectionLabel title="Today" />
        <Box className="mb-3 grid gap-3 sm:grid-cols-2 xl:grid-cols-4">
          <TodayStat
            label="Sales"
            value={inr(view.today.sales.inclusive)}
            hint={`${countLabel(view.today.sales.qty, "unit")} sold · tax ${inr(view.today.sales.tax)}`}
          />
          <TodayStat
            label="Net sales"
            value={inr(view.today.netSales ?? view.today.sales.inclusive)}
            hint={`COGS ${inr(view.today.sales.cogs)}`}
          />
          <TodayStat label="Cash" value={inr(view.today.cash ?? "0.00")} hint="Collected today" />
          <TodayStat
            label="Udhaar"
            value={inr(view.today.udhaar ?? "0.00")}
            hint={`Average bill ${inr(view.today.averageBill ?? "0.00")}`}
          />
        </Box>
        <StatStrip
          className="mb-0 bg-paper"
          items={[
            { label: "Purchases", value: inr(view.today.purchases.total) },
            { label: "Expenses", value: inr(view.today.expenses) },
            {
              label: "Returns",
              value: inr(view.today.returns ?? view.window.returns ?? "0.00"),
            },
            { label: "Taxable sales", value: inr(view.today.sales.taxable) },
            { label: "Sales tax", value: inr(view.today.sales.tax) },
          ]}
        />
      </Box>

      <Box>
        <SectionLabel title="Selected period" hint="Figures follow the dates above" />
        <Box className="grid gap-3 xl:grid-cols-[1.35fr_1fr_1fr_1fr]">
          <Box className="rounded-xl bg-dark px-5 py-5 text-white shadow-card">
            <Box className="flex items-start justify-between gap-3">
              <Text className="text-xs font-bold tracking-[0.06em] text-mint uppercase">Sales</Text>
              <span className="text-mint">
                <IconReceipt size={18} />
              </span>
            </Box>
            <FitText className="mt-2 text-3xl font-extrabold text-white tabular-nums">
              {inr(view.window.sales.inclusive)}
            </FitText>
            <Text className="mt-1 text-13 text-mint">
              {countLabel(view.window.sales.qty, "unit")} sold · {countLabel(billCount, "bill")}
            </Text>
            {salesSeries.length > 1 ? (
              <Box className="mt-4">
                <Spark data={salesSeries} color="var(--color-mint)" />
              </Box>
            ) : null}
          </Box>
          <KpiCard
            label="Gross profit"
            value={inr(windowGross)}
            hint={`${percent(windowMargin)} margin`}
            icon={<IconChart size={18} />}
          />
          <KpiCard
            label="Net after expenses"
            value={inr(windowNet)}
            hint={`Expenses ${inr(view.window.expenses)}`}
            icon={<IconCash size={18} />}
            valueClass={windowNet < 0 ? "text-rose" : "text-dark"}
          />
          <KpiCard
            label="Purchases"
            value={inr(view.window.purchases.total)}
            hint={`${countLabel(view.window.purchases.qty, "unit")} purchased · tax ${inr(view.window.purchases.tax)}`}
            icon={<IconBox size={18} />}
            extra={purchaseSeries.length > 1 ? <Spark data={purchaseSeries} /> : undefined}
          />
        </Box>
        <StatStrip
          className="mt-3 mb-0"
          items={[
            {
              label: "Sales tax",
              value: inr(view.window.sales.tax),
              hint: `Taxable ${inr(view.window.sales.taxable)}`,
            },
            {
              label: "COGS",
              value: inr(view.window.sales.cogs),
              hint: `Sold ${countLabel(view.window.sales.qty, "unit")}`,
            },
            {
              label: "Cash share",
              value: percent(cashShare),
              hint: `Cash ${inr(cashTotal)}`,
            },
            {
              label: "Returns",
              value: inr(view.window.returns ?? "0.00"),
            },
            {
              label: "Collected",
              value: inr(collectedTotal),
              hint: `Udhaar ${inr(view.window.collected.udhaar)}`,
            },
            {
              label: "Purchase tax",
              value: inr(view.window.purchases.tax),
              hint: `Taxable ${inr(view.window.purchases.taxable)}`,
            },
          ]}
        />
      </Box>

      <Box className="grid gap-3 xl:grid-cols-[1.45fr_1fr]">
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
        <Panel title="Payment modes" hint="Collections by mode, including udhaar, in this range">
          <SalesChart kind="donut" format={inr} slices={collectionSlices(view)} buckets={[]} />
        </Panel>
      </Box>

      <Box className="grid gap-3 xl:grid-cols-2">
        <Panel title="Expenses" hint="Largest categories in this range">
          {expenseLines.length === 0 ? (
            <Text className="text-13 text-muted">No expenses in this range</Text>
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
            <Text className="text-13 text-muted">No sellers in this range</Text>
          ) : (
            topSellers.map((seller, index) => (
              <Box key={seller.name} className="mb-1 last:mb-0">
                <HBar
                  rank={index + 1}
                  label={seller.name}
                  right={inr(seller.amount)}
                  pct={(moneyNumber(seller.amount) / sellerMax) * 100}
                  color="var(--color-mid)"
                />
                <Text className="-mt-1.5 mb-2 pl-7 text-xs text-muted">
                  {countLabel(seller.qty, "unit")}
                </Text>
              </Box>
            ))
          )}
        </Panel>
      </Box>

      <Box className="grid gap-3 xl:grid-cols-[1.2fr_1fr]">
        <Panel
          title="Stock"
          hint="Open a count to review those products"
          action={
            <TextLink to="/inventory">
              Inventory
              <IconArrowRight size={14} />
            </TextLink>
          }
        >
          <Box className="grid gap-2 sm:grid-cols-2">
            <StockTile
              label="Low stock"
              value={view.stock.low}
              to="/inventory?filter=low"
              tone="amber"
            />
            <StockTile
              label="Out of stock"
              value={view.stock.out}
              to="/inventory?filter=out"
              tone="rose"
            />
            <StockTile
              label="Expiring"
              value={view.stock.expiring}
              to="/inventory?filter=expiring"
              tone="gold"
            />
            <StockTile
              label="Expired"
              value={view.stock.expired}
              to="/inventory?filter=expired"
              tone="ink"
            />
          </Box>
        </Panel>
        <Panel title="Dues" hint="Still owed, not limited to this range">
          <Box className="grid gap-2">
            <DueRow label="Customer dues" value={inr(view.dues.patients)} to="/patients" />
            <DueRow label="Hospital dues" value={inr(view.dues.hospitals)} to="/hospitals" />
            <DueRow
              label="Distributor dues"
              value={inr(view.dues.distributors)}
              to="/distributors"
            />
          </Box>
        </Panel>
      </Box>

      <Box className={view.month ? "grid gap-3 xl:grid-cols-[1.3fr_0.7fr]" : "grid gap-3"}>
        <Panel
          title="Recent bills"
          hint="Newest six invoices"
          action={
            <TextLink to="/sales">
              All sales
              <IconArrowRight size={14} />
            </TextLink>
          }
        >
          {recent.length === 0 ? (
            <Text className="text-13 text-muted">No bills yet</Text>
          ) : (
            recent.map((bill) => (
              <Box
                key={bill.number}
                className="grid grid-cols-[1fr_auto] items-center gap-3 border-b border-line py-3 last:border-b-0"
              >
                <Box className="min-w-0">
                  <Text className="truncate text-sm font-semibold text-dark">{bill.number}</Text>
                  <Box className="mt-1 flex flex-wrap items-center gap-1.5">
                    <Text className="truncate text-13 text-muted">{bill.patient}</Text>
                    <TonePill tone={tenderTone(bill.tender)}>{payLabel(bill.tender)}</TonePill>
                  </Box>
                </Box>
                <Text className="text-base font-extrabold text-dark tabular-nums">
                  {inr(bill.payable)}
                </Text>
              </Box>
            ))
          )}
        </Panel>
        {view.month ? (
          <Panel title="This month" hint="Calendar month, independent of the range above">
            <Box className="grid gap-3">
              <MonthStat label="Sales" value={inr(view.month.netSales)} />
              <MonthStat label="Purchases" value={inr(view.month.purchases)} />
              <MonthStat label="Expenses" value={inr(view.month.expenses)} />
            </Box>
          </Panel>
        ) : null}
      </Box>
    </Box>
  );
}

function collectionSlices(view: DashboardSnapshot) {
  const collected = view.window.collected;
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
    {
      key: "udhaar",
      label: "Udhaar",
      color: "var(--color-rose)",
      amount: moneyNumber(collected.udhaar),
    },
  ];
}

function tenderTone(tender: string) {
  if (tender === "cash") return "green" as const;
  if (tender === "udhaar" || tender === "credit") return "amber" as const;
  if (tender === "upi") return "blue" as const;
  if (tender === "card") return "teal" as const;
  return "gray" as const;
}

function SectionLabel({ title, hint }: { title: string; hint?: string }) {
  return (
    <Box className="mb-3 flex flex-wrap items-baseline justify-between gap-2">
      <Heading level={3} className="text-sm tracking-[0.04em] uppercase">
        {title}
      </Heading>
      {hint ? <Text className="text-xs text-muted">{hint}</Text> : null}
    </Box>
  );
}

function TodayStat({ label, value, hint }: { label: string; value: string; hint: string }) {
  return (
    <Box className="rounded-lg border border-line bg-paper px-4 py-3">
      <Text className="text-[11px] font-bold tracking-[0.06em] text-muted uppercase">{label}</Text>
      <FitText className="mt-1 text-2xl font-extrabold text-dark tabular-nums">{value}</FitText>
      <Text className="mt-1 text-xs text-muted">{hint}</Text>
    </Box>
  );
}

function KpiCard({
  label,
  value,
  hint,
  extra,
  icon,
  valueClass,
}: {
  label: string;
  value: string;
  hint: string;
  extra?: ReactNode;
  icon: ReactNode;
  valueClass?: string;
}) {
  return (
    <Box className="rounded-xl border border-line bg-paper px-4 py-4 shadow-sm">
      <Box className="flex items-start justify-between gap-3">
        <Text className="text-[11px] font-bold tracking-[0.06em] text-muted uppercase">
          {label}
        </Text>
        <span className="text-mid">{icon}</span>
      </Box>
      <FitText
        className={cn("mt-2 text-2xl font-extrabold tabular-nums", valueClass ?? "text-dark")}
      >
        {value}
      </FitText>
      <Text className="mt-1 text-xs text-muted">{hint}</Text>
      {extra ? <Box className="mt-3">{extra}</Box> : null}
    </Box>
  );
}

function Panel({
  title,
  hint,
  action,
  children,
}: {
  title: string;
  hint: string;
  action?: ReactNode;
  children: ReactNode;
}) {
  return (
    <Box className="rounded-xl border border-line bg-paper px-4 py-4 shadow-card">
      <Box className="mb-3 flex items-start justify-between gap-3">
        <Box className="min-w-0">
          <Heading level={3} className="text-base">
            {title}
          </Heading>
          <Text className="mt-0.5 text-xs text-muted">{hint}</Text>
        </Box>
        {action}
      </Box>
      {children}
    </Box>
  );
}

function StockTile({
  label,
  value,
  to,
  tone,
}: {
  label: string;
  value: number;
  to: string;
  tone: "amber" | "rose" | "gold" | "ink";
}) {
  const valueClass =
    value <= 0
      ? "text-dark"
      : tone === "rose"
        ? "text-rose"
        : tone === "ink"
          ? "text-ink-2"
          : "text-gold-d";
  const bar =
    tone === "rose"
      ? "border-l-rose"
      : tone === "amber"
        ? "border-l-amber"
        : tone === "gold"
          ? "border-l-gold"
          : "border-l-ink-2";
  return (
    <Link
      to={to}
      className={cn(
        "rounded-lg border border-line border-l-4 bg-wash-2 px-3 py-3 no-underline transition-colors duration-200 hover:bg-wash",
        bar,
      )}
    >
      <Text className="text-[11px] font-bold tracking-[0.05em] text-muted uppercase">{label}</Text>
      <Text className={cn("mt-1 text-2xl font-extrabold tabular-nums", valueClass)}>{value}</Text>
    </Link>
  );
}

function DueRow({ label, value, to }: { label: string; value: string; to: string }) {
  return (
    <Link
      to={to}
      className="flex items-center justify-between gap-3 rounded-lg border border-line px-3 py-3 no-underline transition-colors duration-200 hover:bg-wash-2"
    >
      <Text className="text-13 font-semibold text-ink">{label}</Text>
      <Box className="flex items-center gap-2">
        <Text className="text-base font-extrabold text-dark tabular-nums">{value}</Text>
        <span className="text-muted">
          <IconArrowRight size={14} />
        </span>
      </Box>
    </Link>
  );
}

function MonthStat({ label, value }: { label: string; value: string }) {
  return (
    <Box className="flex items-baseline justify-between gap-3 border-b border-line pb-3 last:border-b-0 last:pb-0">
      <Text className="text-13 text-muted">{label}</Text>
      <Text className="text-base font-extrabold text-dark tabular-nums">{value}</Text>
    </Box>
  );
}

function TextLink({ to, children }: { to: string; children: ReactNode }) {
  return (
    <Link
      to={to}
      className="inline-flex shrink-0 items-center gap-1 text-13 font-semibold text-mid no-underline hover:text-dark"
    >
      {children}
    </Link>
  );
}
