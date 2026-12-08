export type OfferType = "pct" | "flat";
export type OfferScope = "all" | "product";

export type Offer = {
  id: string;
  title: string;
  code: string;
  type: OfferType;
  value: number;
  scope: OfferScope;
  target: string | null;
  startsAt?: string | null;
  endsAt?: string | null;
  active: boolean;
  itemCount: number;
};

export type OfferProduct = {
  productId: string;
  name: string;
};

export type OfferDraft = {
  title: string;
  code: string;
  type: OfferType;
  value: string;
  scope: OfferScope;
  target: string;
  startsAt: string;
  endsAt: string;
};

export type OfferAccess = {
  create: boolean;
  update: boolean;
  delete: boolean;
};

export type OfferPayload = {
  title: string;
  code: string;
  type: OfferType;
  value: number;
  scope: OfferScope;
  target: string | null;
  startsAt: string;
  endsAt: string;
};

export function canOpenOffers(role: string | null | undefined, permissions: string[] | undefined) {
  return role === "owner" || (permissions ?? []).includes("offers:read");
}

export function offerAccess(
  role: string | null | undefined,
  permissions: string[] | undefined,
): OfferAccess {
  const owner = role === "owner";
  const keys = permissions ?? [];
  return {
    create: owner || keys.includes("offers:create"),
    update: owner || keys.includes("offers:update"),
    delete: owner || keys.includes("offers:delete"),
  };
}

export function blankDraft(now = new Date()): OfferDraft {
  const start = roundMinute(now);
  const end = new Date(start.getTime() + 7 * 24 * 60 * 60 * 1000);
  return {
    title: "",
    code: "",
    type: "pct",
    value: "10",
    scope: "all",
    target: "",
    startsAt: toLocalInput(start),
    endsAt: toLocalInput(end),
  };
}

export function draftFromOffer(offer: Offer): OfferDraft {
  const fallback = blankDraft();
  return {
    title: offer.title,
    code: offer.code,
    type: offer.type,
    value: String(offer.value),
    scope: offer.scope,
    target: offer.target ?? "",
    startsAt: offer.startsAt ? toLocalInput(offer.startsAt) : fallback.startsAt,
    endsAt: offer.endsAt ? toLocalInput(offer.endsAt) : fallback.endsAt,
  };
}

export function draftProblem(draft: OfferDraft): string | null {
  if (!draft.title.trim() || !draft.code.trim()) return "Title and coupon code are required";
  if (!money(draft.value)) return "Discount must be greater than zero";
  if (draft.type === "pct" && Number(draft.value) > 100) {
    return "Percent discount cannot exceed 100";
  }
  if (draft.scope === "product" && !draft.target.trim()) return "Product is required";
  if (!draft.startsAt) return "Start is required";
  if (!draft.endsAt) return "End is required";
  if (Number.isNaN(new Date(draft.startsAt).getTime())) return "Start is invalid";
  if (Number.isNaN(new Date(draft.endsAt).getTime())) return "End is invalid";
  if (new Date(draft.endsAt) <= new Date(draft.startsAt)) return "End must be after the start";
  return null;
}

export function draftIsValid(draft: OfferDraft): boolean {
  return draftProblem(draft) == null;
}

export function payload(draft: OfferDraft): OfferPayload {
  return {
    title: draft.title.trim(),
    code: draft.code.trim().toUpperCase(),
    type: draft.type,
    value: Number(draft.value),
    scope: draft.scope,
    target: draft.scope === "product" ? draft.target : null,
    startsAt: new Date(draft.startsAt).toISOString(),
    endsAt: new Date(draft.endsAt).toISOString(),
  };
}

export function discountLabel(type: OfferType, value: number): string {
  const shown = Number.isInteger(value) ? String(value) : String(value);
  return type === "pct" ? `${shown}% OFF` : `₹${shown} OFF`;
}

export function appliesLabel(scope: OfferScope): string {
  return scope === "all" ? "all products" : "1 product";
}

export function offerWindowLabel(
  startsAt: string | null | undefined,
  endsAt: string | null | undefined,
) {
  if (!startsAt || !endsAt) return "Set a start and end before going live";
  return `${formatWhen(startsAt)} – ${formatWhen(endsAt)}`;
}

function money(raw: string): boolean {
  const value = Number(raw);
  if (!Number.isFinite(value) || value <= 0) return false;
  return /^\d+(\.\d{1,2})?$/.test(raw.trim());
}

function roundMinute(date: Date) {
  const next = new Date(date);
  next.setSeconds(0, 0);
  return next;
}

function toLocalInput(value: string | Date) {
  const date = value instanceof Date ? value : new Date(value);
  if (Number.isNaN(date.getTime())) return "";
  const pad = (part: number) => String(part).padStart(2, "0");
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:${pad(date.getMinutes())}`;
}

function formatWhen(value: string) {
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return value;
  return date.toLocaleString(undefined, {
    day: "numeric",
    month: "short",
    year: "numeric",
    hour: "2-digit",
    minute: "2-digit",
  });
}
