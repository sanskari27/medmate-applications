import { useId, useState, type PointerEvent } from "react";
import { Box, FitText, Text } from "@medmate/ui";
import { inr, inrShort, moneyTicks, percent } from "@/libs/utils/dashboardUtils/model";
import { cn } from "@/libs/utils/className";

const SPARK_WIDTH = 132;
const SPARK_HEIGHT = 36;

export function Spark({ data, color = "var(--color-mid)" }: { data: number[]; color?: string }) {
  const max = Math.max(...data, 1);
  const min = Math.min(...data, 0);
  const range = max - min || 1;
  const steps = Math.max(1, data.length - 1);
  const points = data.map((value, index) => ({
    x: (index / steps) * SPARK_WIDTH,
    y: SPARK_HEIGHT - 2 - ((value - min) / range) * (SPARK_HEIGHT - 5),
  }));
  const line = points.map((point) => `${point.x},${point.y}`).join(" L ");
  const last = points[points.length - 1];
  return (
    <svg
      viewBox={`0 0 ${SPARK_WIDTH} ${SPARK_HEIGHT}`}
      preserveAspectRatio="none"
      aria-hidden
      className="block h-9 w-full"
    >
      <path
        d={`M ${line} L ${SPARK_WIDTH},${SPARK_HEIGHT} L 0,${SPARK_HEIGHT} Z`}
        fill={color}
        opacity="0.12"
      />
      <path
        d={`M ${line}`}
        fill="none"
        stroke={color}
        strokeWidth="2"
        strokeLinecap="round"
        strokeLinejoin="round"
      />
      {last ? <circle cx={last.x} cy={last.y} r="2.6" fill={color} /> : null}
    </svg>
  );
}

export function HBar({
  label,
  right,
  pct,
  color,
  rank,
}: {
  label: string;
  right: string;
  pct: number;
  color: string;
  rank?: number;
}) {
  return (
    <Box className="mb-[11px]">
      <Box className="mb-1 flex items-center justify-between gap-2.5 text-13">
        <Box className="flex min-w-0 items-center gap-2">
          {rank ? (
            <Text
              as="span"
              className="inline-flex h-5 w-5 shrink-0 items-center justify-center rounded-full bg-wash text-[11px] font-bold text-mid"
            >
              {rank}
            </Text>
          ) : null}
          <Text as="span" className="truncate font-semibold text-ink" title={label}>
            {label}
          </Text>
        </Box>
        <Text as="span" className="shrink-0 font-semibold text-dark tabular-nums">
          {right}
        </Text>
      </Box>
      <Box
        className={
          rank
            ? "ml-7 h-2 overflow-hidden rounded-full bg-wash"
            : "h-2 overflow-hidden rounded-full bg-wash"
        }
      >
        <Box
          className="h-full rounded-full"
          style={{ width: `${Math.max(pct, 0)}%`, background: color }}
        />
      </Box>
    </Box>
  );
}

type PaymentMode = { key: string; label: string; color: string; amount: number };

export function PaymentSplit({ modes, udhaar }: { modes: PaymentMode[]; udhaar: number }) {
  const used = modes.filter((mode) => mode.amount !== 0);
  if (used.length === 0 && udhaar === 0) {
    return (
      <Text className="px-5 py-8 text-center text-13 text-muted">
        No collections in this period.
      </Text>
    );
  }
  const collected = used.reduce((sum, mode) => sum + mode.amount, 0);
  // Refunds can take a mode below zero. It keeps its row, but it has no share of the bar.
  const received = used.filter((mode) => mode.amount > 0);
  const receivedTotal = received.reduce((sum, mode) => sum + mode.amount, 0);
  return (
    <Box>
      <Text className="text-xs font-semibold text-muted">Collected</Text>
      <FitText className="text-2xl font-extrabold text-dark tabular-nums">{inr(collected)}</FitText>
      {received.length > 0 ? (
        <Box className="mt-4 flex h-9 gap-0.5 overflow-hidden rounded-sm" aria-hidden>
          {received.map((mode) => (
            <Box
              key={mode.key}
              className="min-w-1"
              style={{ flexGrow: mode.amount, flexBasis: 0, background: mode.color }}
              title={`${mode.label}: ${inr(mode.amount)}`}
            />
          ))}
        </Box>
      ) : null}
      <Box className="mt-3">
        {used.map((mode) => (
          <Box
            key={mode.key}
            className="flex items-center gap-2.5 border-b border-line py-2.5 text-13"
          >
            <span
              className="h-[11px] w-[11px] shrink-0 rounded-[3px]"
              style={{ background: mode.color }}
            />
            <Text as="span" className="font-semibold text-ink">
              {mode.label}
            </Text>
            {mode.amount > 0 ? (
              <Text as="span" className="text-muted tabular-nums">
                {percent((mode.amount / receivedTotal) * 100)}
              </Text>
            ) : null}
            <Text as="span" className="ml-auto font-bold text-dark tabular-nums">
              {inr(mode.amount)}
            </Text>
          </Box>
        ))}
      </Box>
      {udhaar !== 0 ? (
        <Box className="mt-3 flex items-center justify-between gap-3 rounded-lg bg-amber-bg px-3 py-2.5 text-amber-ink">
          <Box>
            <Text className="text-13 font-semibold text-amber-ink">Udhaar given</Text>
            <Text className="text-xs text-amber-ink">Still to collect, not in the total above</Text>
          </Box>
          <Text className="shrink-0 text-base font-extrabold text-amber-ink tabular-nums">
            {inr(udhaar)}
          </Text>
        </Box>
      ) : null}
    </Box>
  );
}

type TradeBucket = { label: string; sales: number; purchases: number };

const SALES_COLOR = "var(--color-mid)";
const PURCHASES_COLOR = "var(--color-gold-d)";

export function RunningTotals({ buckets }: { buckets: TradeBucket[] }) {
  const clip = useId();
  const [picked, setPicked] = useState<number | null>(null);
  if (!buckets.some((bucket) => bucket.sales !== 0 || bucket.purchases !== 0)) {
    return (
      <Text className="px-5 py-8 text-center text-13 text-muted">No activity in this period.</Text>
    );
  }

  let sales = 0;
  let purchases = 0;
  const points = buckets.map((bucket) => {
    sales += bucket.sales;
    purchases += bucket.purchases;
    return { label: bucket.label, day: bucket, sales, purchases };
  });
  const end = points.length - 1;
  // A shorter range can arrive while a later day is still picked.
  const hovered = picked !== null && picked <= end ? points[picked] : null;
  const shown = hovered ?? points[end];
  const shownIndex = points.indexOf(shown);
  const ahead = shown.sales - shown.purchases;

  const summary = (
    <Box className="mb-4 flex flex-wrap items-end justify-between gap-x-6 gap-y-3">
      <Box>
        <Text className="text-xs font-semibold text-muted">
          {hovered ? `Up to ${hovered.label}` : "Whole period"}
        </Text>
        <Text className="text-lg font-extrabold text-dark tabular-nums">
          {ahead === 0
            ? "Sales equal purchases"
            : `${ahead > 0 ? "Sales" : "Purchases"} ahead by ${inr(Math.abs(ahead))}`}
        </Text>
      </Box>
      <Box className="flex flex-wrap gap-x-6 gap-y-2">
        <SeriesTotal
          label="Sales"
          color={SALES_COLOR}
          total={shown.sales}
          note={hovered ? `${hovered.label}: ${inr(hovered.day.sales)}` : "Total"}
        />
        <SeriesTotal
          label="Purchases"
          color={PURCHASES_COLOR}
          total={shown.purchases}
          note={hovered ? `${hovered.label}: ${inr(hovered.day.purchases)}` : "Total"}
        />
      </Box>
    </Box>
  );

  if (end === 0) {
    const most = Math.max(sales, purchases, 1);
    return (
      <Box>
        {summary}
        <HBar label="Sales" right={inr(sales)} pct={(sales / most) * 100} color={SALES_COLOR} />
        <HBar
          label="Purchases"
          right={inr(purchases)}
          pct={(purchases / most) * 100}
          color={PURCHASES_COLOR}
        />
      </Box>
    );
  }

  const values = points.flatMap((point) => [point.sales, point.purchases]);
  const ticks = moneyTicks(Math.min(0, ...values), Math.max(0, ...values));
  const low = ticks[0];
  const high = ticks[ticks.length - 1];
  const x = (index: number) => (index / end) * 100;
  const y = (value: number) => ((high - value) / (high - low)) * 100;
  const line = (key: "sales" | "purchases") =>
    points.map((point, index) => `${x(index)},${y(point[key])}`);
  const salesLine = line("sales");
  const purchasesLine = line("purchases");
  const gap = `M ${salesLine.join(" L ")} L ${[...purchasesLine].reverse().join(" L ")} Z`;
  const labelCount = end < 7 ? end : 4;
  const labelled = Array.from({ length: labelCount + 1 }, (_, index) =>
    Math.round((index * end) / labelCount),
  );

  function pick(event: PointerEvent<HTMLElement>) {
    const box = event.currentTarget.getBoundingClientRect();
    const share = (event.clientX - box.left) / box.width;
    setPicked(Math.min(end, Math.max(0, Math.round(share * end))));
  }

  return (
    <Box>
      {summary}
      <Box className="flex gap-3">
        <Box className="relative h-[220px] w-12 shrink-0" aria-hidden>
          {ticks.map((tick) => (
            <Text
              key={tick}
              className="absolute right-0 -translate-y-1/2 text-xs text-muted tabular-nums"
              style={{ top: `${y(tick)}%` }}
            >
              {inrShort(tick)}
            </Text>
          ))}
        </Box>
        <Box className="min-w-0 flex-1">
          <Box
            data-testid="running-totals-plot"
            className="relative h-[220px] touch-pan-y rounded-xs focus-within:shadow-focus"
            onPointerDown={pick}
            onPointerMove={pick}
            onPointerLeave={() => setPicked(null)}
          >
            <svg
              viewBox="0 0 100 100"
              preserveAspectRatio="none"
              aria-hidden
              className="absolute inset-0 h-full w-full overflow-visible"
            >
              <clipPath id={`${clip}-sales`}>
                <path d={`M 0,100 L ${salesLine.join(" L ")} L 100,100 Z`} />
              </clipPath>
              <clipPath id={`${clip}-purchases`}>
                <path d={`M 0,100 L ${purchasesLine.join(" L ")} L 100,100 Z`} />
              </clipPath>
              {ticks.map((tick) => (
                <path
                  key={tick}
                  d={`M 0,${y(tick)} H 100`}
                  stroke={tick === 0 ? "var(--color-line-2)" : "var(--color-line)"}
                  vectorEffect="non-scaling-stroke"
                />
              ))}
              <path
                d={gap}
                clipPath={`url(#${clip}-sales)`}
                fill="var(--color-mint)"
                opacity="0.35"
              />
              <path
                d={gap}
                clipPath={`url(#${clip}-purchases)`}
                fill="var(--color-lgold)"
                opacity="0.55"
              />
              {hovered ? (
                <path
                  d={`M ${x(shownIndex)},0 V 100`}
                  stroke="var(--color-muted)"
                  vectorEffect="non-scaling-stroke"
                />
              ) : null}
              {[
                { points: purchasesLine, color: PURCHASES_COLOR },
                { points: salesLine, color: SALES_COLOR },
              ].map((series) => (
                <path
                  key={series.color}
                  d={`M ${series.points.join(" L ")}`}
                  fill="none"
                  stroke={series.color}
                  strokeWidth="2"
                  strokeLinejoin="round"
                  strokeLinecap="round"
                  vectorEffect="non-scaling-stroke"
                />
              ))}
            </svg>
            {[
              { value: shown.purchases, color: PURCHASES_COLOR },
              { value: shown.sales, color: SALES_COLOR },
            ].map((dot) => (
              <span
                key={dot.color}
                className="pointer-events-none absolute h-2.5 w-2.5 -translate-x-1/2 -translate-y-1/2 rounded-full ring-2 ring-paper"
                style={{
                  left: `${x(shownIndex)}%`,
                  top: `${y(dot.value)}%`,
                  background: dot.color,
                }}
              />
            ))}
            {/* Keyboard and screen reader way to walk the days. The pointer uses the plot itself. */}
            <input
              type="range"
              min={0}
              max={end}
              value={shownIndex}
              onChange={(event) => setPicked(Number(event.target.value))}
              onBlur={() => setPicked(null)}
              aria-label="Sales and purchases by date"
              aria-valuetext={`Up to ${shown.label}: sales ${inr(shown.sales)}, purchases ${inr(shown.purchases)}`}
              className="pointer-events-none absolute inset-0 h-full w-full opacity-0"
            />
          </Box>
          <Box className="relative mt-2 h-4" aria-hidden>
            {labelled.map((index) => (
              <Text
                key={index}
                className={cn(
                  "absolute text-xs whitespace-nowrap text-muted",
                  index === end ? "-translate-x-full" : index > 0 && "-translate-x-1/2",
                )}
                style={{ left: `${x(index)}%` }}
              >
                {points[index].label}
              </Text>
            ))}
          </Box>
        </Box>
      </Box>
    </Box>
  );
}

function SeriesTotal({
  label,
  color,
  total,
  note,
}: {
  label: string;
  color: string;
  total: number;
  note: string;
}) {
  return (
    <Box>
      <Text className="flex items-center gap-2 text-xs font-semibold text-ink">
        <span className="h-[3px] w-4 rounded-full" style={{ background: color }} />
        {label}
      </Text>
      <Text className="text-sm font-extrabold text-dark tabular-nums">{inr(total)}</Text>
      <Text className="text-xs text-muted tabular-nums">{note}</Text>
    </Box>
  );
}
