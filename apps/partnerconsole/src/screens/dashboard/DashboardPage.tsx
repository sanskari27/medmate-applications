import { useEffect, useState } from "react";
import { Box, Button, Heading, Text } from "@medmate/ui";
import { problemMessage } from "@/libs/utils/problemMessage";
import { asyncView } from "@/libs/types/asyncState";
import { useAppDispatch, useAppSelector } from "@/store/hooks";
import { useAuthState } from "@/store/slices/auth";
import { loadDashboard, selectDashboard } from "@/store/slices/dashboard";
import {
  greeting,
  inr,
  kolkataDate,
  type DashboardPeriod,
  type DashboardRange,
} from "@/libs/utils/dashboardUtils/model";

const RANGES: { id: DashboardRange; label: string }[] = [
  { id: "7d", label: "7D" },
  { id: "30d", label: "30D" },
  { id: "12m", label: "12M" },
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

  return (
    <Box className="mx-auto max-w-[1680px]">
      <Box className="mb-3.5 rounded-lg border border-line bg-paper px-5 py-[18px] shadow-sm">
        <Heading level={2} className="text-[23px]">
          {greeting(now, session?.account.displayName ?? "")}
        </Heading>
        <Text className="mt-[5px] text-[13px] text-muted">{kolkataDate(now)}</Text>
        {view.disclaimer ? (
          <Text className="mt-2 text-[12.5px] text-muted">{view.disclaimer}</Text>
        ) : null}
      </Box>

      <Box className="mb-3 flex flex-wrap gap-2">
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

      <Heading level={3} className="mb-2">
        Today
      </Heading>
      <PeriodGrid period={view.today} />

      <Heading level={3} className="mt-6 mb-2">
        Selected range
      </Heading>
      <PeriodGrid period={view.window} />

      <Heading level={3} className="mt-6 mb-2">
        Recent bills
      </Heading>
      <Box className="overflow-hidden rounded-md border border-line bg-paper shadow-sm">
        {recent.length === 0 ? (
          <Text className="px-4 py-3 text-[13px] text-muted">No bills yet</Text>
        ) : (
          recent.map((bill) => (
            <Box
              key={bill.number}
              className="grid grid-cols-[1fr_auto] gap-2 border-b border-line px-4 py-3 last:border-b-0"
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
      </Box>

      <Heading level={3} className="mt-6 mb-2">
        Top sellers
      </Heading>
      <Box className="overflow-hidden rounded-md border border-line bg-paper shadow-sm">
        {topSellers.length === 0 ? (
          <Text className="px-4 py-3 text-[13px] text-muted">No sellers in this range</Text>
        ) : (
          topSellers.map((seller) => (
            <Box
              key={seller.name}
              className="grid grid-cols-[1fr_auto] gap-2 border-b border-line px-4 py-3 last:border-b-0"
            >
              <Box>
                <Text className="text-[13.5px] font-semibold text-dark">{seller.name}</Text>
                <Text className="text-[12.5px] text-muted">{seller.qty} units</Text>
              </Box>
              <Text className="font-display text-[16px] font-extrabold text-dark tabular-nums">
                {inr(seller.amount)}
              </Text>
            </Box>
          ))
        )}
      </Box>

      <Box className="mt-[22px] grid overflow-hidden rounded-md border border-line bg-paper shadow-sm sm:grid-cols-2 xl:grid-cols-3">
        <Rail label="Patient dues" value={inr(view.dues.patients)} />
        <Rail label="Distributor dues" value={inr(view.dues.distributors)} />
        <Rail label="Low stock" value={String(view.stock.low)} />
        <Rail label="Out of stock" value={String(view.stock.out)} />
        <Rail label="Expiring" value={String(view.stock.expiring)} />
        <Rail label="Expired" value={String(view.stock.expired)} />
      </Box>
    </Box>
  );
}

function PeriodGrid({ period }: { period: DashboardPeriod }) {
  return (
    <Box className="grid overflow-hidden rounded-md border border-line bg-paper shadow-sm sm:grid-cols-2 xl:grid-cols-4">
      <Rail label="Sales" value={inr(period.sales.inclusive)} hint={`${period.sales.qty} units`} />
      <Rail label="Taxable sales" value={inr(period.sales.taxable)} />
      <Rail label="Sales tax" value={inr(period.sales.tax)} />
      <Rail label="COGS" value={inr(period.sales.cogs)} />
      <Rail
        label="Purchases"
        value={inr(period.purchases.total)}
        hint={`${period.purchases.qty} units`}
      />
      <Rail label="Purchase tax" value={inr(period.purchases.tax)} />
      <Rail label="Expenses" value={inr(period.expenses)} />
    </Box>
  );
}

function Rail({ label, value, hint }: { label: string; value: string; hint?: string }) {
  return (
    <Box className="border-line px-4 py-3 sm:border-r sm:last:border-r-0">
      <Text className="text-xs font-bold tracking-[0.05em] text-muted uppercase">{label}</Text>
      <Text className="mt-[3px] font-display text-[18px] font-extrabold text-dark tabular-nums">
        {value}
      </Text>
      {hint ? <Text className="text-[12px] text-muted">{hint}</Text> : null}
    </Box>
  );
}
