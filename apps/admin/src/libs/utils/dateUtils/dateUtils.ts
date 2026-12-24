const DAY = /^\d{4}-\d{2}-\d{2}$/;

export function displayDateTime(iso: string | number): string {
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) return "—";
  return date.toLocaleString("en-IN", {
    day: "2-digit",
    month: "short",
    year: "numeric",
    // A date without a time, such as "2026-12-24", has no hour to show.
    ...(DAY.test(String(iso)) ? {} : { hour: "2-digit", minute: "2-digit" }),
    timeZone: "Asia/Kolkata",
  });
}

export function kolkataInputToIso(value: string): string | undefined {
  const trimmed = value.trim();
  if (!trimmed) return undefined;
  const withSeconds = /^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}$/.test(trimmed) ? `${trimmed}:00` : trimmed;
  const date = new Date(`${withSeconds}+05:30`);
  if (Number.isNaN(date.getTime())) return undefined;
  return date.toISOString();
}

export function isoToKolkataInput(value: string | null | undefined): string {
  if (!value) return "";
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return "";
  return new Intl.DateTimeFormat("en-CA", {
    timeZone: "Asia/Kolkata",
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
    hour: "2-digit",
    minute: "2-digit",
    hourCycle: "h23",
  })
    .format(date)
    .replace(", ", "T");
}

/** The time of day in India, for "Updated 10:32". Another day also gets its date. */
export function displayTime(at: number, now = Date.now()): string {
  const day = (value: number) => isoToKolkataInput(new Date(value).toISOString()).slice(0, 10);
  if (day(at) !== day(now)) return displayDateTime(at);
  return isoToKolkataInput(new Date(at).toISOString()).slice(11);
}

/** How long something waits, in its two largest units. */
export function ageText(since: string, now = Date.now()): string {
  const minutes = Math.floor((now - new Date(since).getTime()) / 60_000);
  if (Number.isNaN(minutes)) return "—";
  if (minutes < 1) return "Less than 1 min";
  if (minutes < 60) return `${minutes} min`;
  const hours = Math.floor(minutes / 60);
  if (hours < 24) return minutes % 60 ? `${hours} h ${minutes % 60} min` : `${hours} h`;
  const days = Math.floor(hours / 24);
  const named = days === 1 ? "1 day" : `${days} days`;
  return hours % 24 ? `${named} ${hours % 24} h` : named;
}

const DAY_MS = 86_400_000;

/** A day with this many days more. A negative number goes back. */
export function addDays(day: string, days: number): string {
  return new Date(Date.parse(`${day}T00:00:00Z`) + days * DAY_MS).toISOString().slice(0, 10);
}

/** The address of a page can hold any text, so a day from there is checked first. */
export function validDay(value: string, fallback: string): string {
  const time = DAY.test(value) ? Date.parse(`${value}T00:00:00Z`) : NaN;
  return !Number.isNaN(time) && new Date(time).toISOString().startsWith(value) ? value : fallback;
}
