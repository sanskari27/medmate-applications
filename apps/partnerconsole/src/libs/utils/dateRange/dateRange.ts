export const DATE_PRESETS = [
  { key: "today", label: "Today" },
  { key: "yesterday", label: "Yesterday" },
  { key: "this-week", label: "This Week" },
  { key: "last-week", label: "Last Week" },
  { key: "last-7", label: "Last 7 Days" },
  { key: "this-month", label: "This Month" },
  { key: "prev-month", label: "Previous Month" },
  { key: "last-30", label: "Last 30 Days" },
  { key: "this-quarter", label: "This Quarter" },
  { key: "prev-quarter", label: "Previous Quarter" },
  { key: "this-fy", label: "Current Fiscal Year" },
  { key: "prev-fy", label: "Previous Fiscal Year" },
  { key: "last-365", label: "Last 365 Days" },
  { key: "all", label: "All" },
  { key: "custom", label: "Custom" },
] as const;

export type DatePreset = (typeof DATE_PRESETS)[number]["key"];

export type DateSpan = { from: string; to: string; label: string };

export function isDatePreset(value: string): value is DatePreset {
  return DATE_PRESETS.some((item) => item.key === value);
}

export function dateRange(
  preset: DatePreset,
  today: string,
  customFrom = "",
  customTo = "",
): DateSpan {
  const label = DATE_PRESETS.find((item) => item.key === preset)?.label ?? "Custom";
  const { year, month } = parts(today);
  switch (preset) {
    case "today":
      return { from: today, to: today, label };
    case "yesterday": {
      const day = shift(today, -1);
      return { from: day, to: day, label };
    }
    case "this-week": {
      const from = shift(today, -weekdayOffset(today));
      return { from, to: shift(from, 6), label };
    }
    case "last-week": {
      const from = shift(today, -weekdayOffset(today) - 7);
      return { from, to: shift(from, 6), label };
    }
    case "last-7":
      return { from: shift(today, -6), to: today, label };
    case "this-month":
      return { from: iso(year, month, 1), to: endOfMonth(year, month), label };
    case "prev-month": {
      const previous = month === 1 ? { year: year - 1, month: 12 } : { year, month: month - 1 };
      return {
        from: iso(previous.year, previous.month, 1),
        to: endOfMonth(previous.year, previous.month),
        label,
      };
    }
    case "last-30":
      return { from: shift(today, -29), to: today, label };
    case "this-quarter":
      return quarter(year, month, label);
    case "prev-quarter": {
      const current = Math.floor((month - 1) / 3);
      const yearOf = current === 0 ? year - 1 : year;
      const quarterIndex = current === 0 ? 3 : current - 1;
      return quarter(yearOf, quarterIndex * 3 + 1, label);
    }
    case "this-fy":
      return fiscal(month >= 4 ? year : year - 1, label);
    case "prev-fy":
      return fiscal((month >= 4 ? year : year - 1) - 1, label);
    case "last-365":
      return { from: shift(today, -364), to: today, label };
    case "all":
      return { from: "2000-01-01", to: today, label };
    case "custom": {
      const from = customFrom || shift(today, -29);
      const to = customTo || today;
      return { from, to, label: `${displayDay(from)} - ${displayDay(to)}` };
    }
  }
}

export function matchPreset(from: string, to: string, today: string): DatePreset {
  for (const item of DATE_PRESETS) {
    if (item.key === "custom") continue;
    const range = dateRange(item.key, today);
    if (range.from === from && range.to === to) return item.key;
  }
  return "custom";
}

export function resolveDateFilter(
  preset: string,
  from: string,
  to: string,
  today: string,
): DateSpan & { preset: DatePreset } {
  if (isDatePreset(preset) && preset !== "custom") {
    return { preset, ...dateRange(preset, today) };
  }
  if (from || to) {
    const matched = from && to ? matchPreset(from, to, today) : "custom";
    if (matched !== "custom") return { preset: matched, ...dateRange(matched, today) };
    return { preset: "custom", ...dateRange("custom", today, from, to) };
  }
  return { preset: "this-month", ...dateRange("this-month", today) };
}

export function displayDay(isoDate: string) {
  const [year, month, day] = isoDate.split("-").map(Number);
  return new Date(Date.UTC(year, (month ?? 1) - 1, day ?? 1)).toLocaleDateString("en-IN", {
    day: "2-digit",
    month: "short",
    year: "numeric",
    timeZone: "UTC",
  });
}

export function spanHint(from: string, to: string) {
  return `${displayDay(from)} - ${displayDay(to)}`;
}

function quarter(year: number, month: number, label: string) {
  const index = Math.floor((month - 1) / 3);
  const start = index * 3 + 1;
  return { from: iso(year, start, 1), to: endOfMonth(year, start + 2), label };
}

function fiscal(startYear: number, label: string) {
  return { from: iso(startYear, 4, 1), to: iso(startYear + 1, 3, 31), label };
}

function weekdayOffset(isoDate: string) {
  const { year, month, day } = parts(isoDate);
  const weekday = new Date(Date.UTC(year, month - 1, day)).getUTCDay();
  return (weekday + 6) % 7;
}

function endOfMonth(year: number, month: number) {
  return new Date(Date.UTC(year, month, 0)).toISOString().slice(0, 10);
}

function shift(isoDate: string, days: number) {
  const { year, month, day } = parts(isoDate);
  const date = new Date(Date.UTC(year, month - 1, day));
  date.setUTCDate(date.getUTCDate() + days);
  return date.toISOString().slice(0, 10);
}

function parts(isoDate: string) {
  const [year, month, day] = isoDate.split("-").map(Number);
  return { year, month: month ?? 1, day: day ?? 1 };
}

function iso(year: number, month: number, day: number) {
  return `${year}-${String(month).padStart(2, "0")}-${String(day).padStart(2, "0")}`;
}
