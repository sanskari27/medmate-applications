export function csvValues(raw: string): string[] {
  return raw
    .split(",")
    .map((part) => part.trim())
    .filter(Boolean);
}

export function toggleCsv(raw: string, value: string): string | null {
  const current = csvValues(raw);
  const next = current.includes(value)
    ? current.filter((item) => item !== value)
    : [...current, value];
  return next.length > 0 ? next.join(",") : null;
}

export function moneyParam(raw: string): string | null {
  const value = raw.trim();
  if (!value) return null;
  const amount = Number(value);
  return Number.isFinite(amount) ? value : null;
}
