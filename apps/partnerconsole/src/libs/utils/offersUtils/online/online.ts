export type OnlineDiscount = "pct" | "flat";

export type OnlineOffer = {
  id: string;
  code: string;
  title: string;
  discountType: OnlineDiscount;
  discountValue: string;
  maxDiscount: string | null;
  minOrder: string | null;
  startsAt: string | null;
  endsAt: string | null;
  maxRedemptions: number | null;
  maxPerCustomer: number | null;
  active: boolean;
  redemptions: number;
  banner: { contentType: string; url: string };
};

export type OnlineDraft = {
  code: string;
  title: string;
  discountType: OnlineDiscount;
  discountValue: string;
  maxDiscount: string;
  minOrder: string;
  startsAt: string;
  endsAt: string;
  maxRedemptions: string;
  maxPerCustomer: string;
  active: boolean;
  banner: File | null;
};

const IMAGES = ["image/jpeg", "image/png", "image/webp"];

export function blankOnlineDraft(): OnlineDraft {
  return {
    code: "",
    title: "",
    discountType: "pct",
    discountValue: "10",
    maxDiscount: "",
    minOrder: "",
    startsAt: "",
    endsAt: "",
    maxRedemptions: "",
    maxPerCustomer: "",
    active: true,
    banner: null,
  };
}

export function draftFromOnline(offer: OnlineOffer): OnlineDraft {
  return {
    code: offer.code,
    title: offer.title,
    discountType: offer.discountType,
    discountValue: trimMoney(offer.discountValue),
    maxDiscount: offer.maxDiscount ? trimMoney(offer.maxDiscount) : "",
    minOrder: offer.minOrder ? trimMoney(offer.minOrder) : "",
    startsAt: toLocalInput(offer.startsAt),
    endsAt: toLocalInput(offer.endsAt),
    maxRedemptions: offer.maxRedemptions?.toString() ?? "",
    maxPerCustomer: offer.maxPerCustomer?.toString() ?? "",
    active: offer.active,
    banner: null,
  };
}

export function onlineProblem(
  draft: OnlineDraft,
  creating: boolean,
): { id: string; message: string } | null {
  if (!draft.code.trim()) {
    return { id: "online-code", message: "Enter a coupon code customers can type at checkout." };
  }
  if (!/^[A-Za-z0-9-]{4,20}$/.test(draft.code.trim())) {
    return {
      id: "online-code",
      message: "Use 4–20 letters, numbers, or hyphens in the coupon code.",
    };
  }
  if (!draft.title.trim()) {
    return { id: "online-title", message: "Enter a title so customers can recognise this offer." };
  }
  if (draft.title.trim().length > 80) {
    return { id: "online-title", message: "Shorten the title to 80 characters or fewer." };
  }
  const discount = Number(draft.discountValue);
  if (!draft.discountValue.trim() || !Number.isFinite(discount) || discount <= 0) {
    return { id: "online-discount", message: "Enter a discount greater than zero." };
  }
  if (draft.discountType === "pct" && discount > 100) {
    return {
      id: "online-discount",
      message: "Percent off cannot be more than 100. Enter 100 or less.",
    };
  }
  if (draft.discountType === "pct" && draft.maxDiscount.trim() && !money(draft.maxDiscount)) {
    return {
      id: "online-max",
      message: "Enter a maximum rupee discount greater than zero, or leave it blank.",
    };
  }
  if (draft.minOrder.trim() && !money(draft.minOrder)) {
    return {
      id: "online-min",
      message: "Enter a minimum order amount greater than zero, or leave it blank.",
    };
  }
  if (draft.maxRedemptions.trim() && countOrNull(draft.maxRedemptions) == null) {
    return {
      id: "online-uses",
      message:
        "Enter a whole number for how many times this coupon can be used, or leave it blank.",
    };
  }
  if (draft.maxPerCustomer.trim() && countOrNull(draft.maxPerCustomer) == null) {
    return {
      id: "online-per-customer",
      message: "Enter a whole number for uses per customer, or leave it blank.",
    };
  }
  if (draft.startsAt && Number.isNaN(new Date(draft.startsAt).getTime())) {
    return { id: "online-starts", message: "Enter a valid start date and time." };
  }
  if (draft.endsAt && Number.isNaN(new Date(draft.endsAt).getTime())) {
    return { id: "online-ends", message: "Enter a valid end date and time." };
  }
  if (draft.startsAt && draft.endsAt && new Date(draft.endsAt) <= new Date(draft.startsAt)) {
    return { id: "online-ends", message: "End the offer after it starts." };
  }
  if (creating && !draft.banner) {
    return { id: "online-banner", message: "Add a banner image for this online offer." };
  }
  if (draft.banner && !IMAGES.includes(draft.banner.type)) {
    return { id: "online-banner", message: "Use a JPEG, PNG, or WebP file for the banner." };
  }
  return null;
}

export function toOnlineFormData(draft: OnlineDraft): FormData {
  const body = new FormData();
  body.append(
    "coupon",
    new Blob([JSON.stringify(onlineJson(draft))], { type: "application/json" }),
  );
  if (draft.banner) body.append("banner", draft.banner);
  return body;
}

export function onlineDiscountLabel(
  offer: Pick<OnlineOffer, "discountType" | "discountValue" | "maxDiscount">,
) {
  if (offer.discountType === "pct") {
    const percent = trimMoney(offer.discountValue);
    return offer.maxDiscount
      ? `${percent}% up to ₹${trimMoney(offer.maxDiscount)}`
      : `${percent}% OFF`;
  }
  return `₹${trimMoney(offer.discountValue)} OFF`;
}

export function onlineWindowLabel(startsAt: string | null, endsAt: string | null) {
  if (!startsAt && !endsAt) return "Always";
  const start = startsAt ? formatWhen(startsAt) : "Now";
  const end = endsAt ? formatWhen(endsAt) : "No end";
  return `${start} – ${end}`;
}

function onlineJson(draft: OnlineDraft) {
  return {
    code: draft.code.trim().toUpperCase(),
    title: draft.title.trim(),
    discountType: draft.discountType,
    discountValue: draft.discountValue.trim(),
    maxDiscount: draft.discountType === "pct" ? blankToNull(draft.maxDiscount) : null,
    minOrder: blankToNull(draft.minOrder),
    startsAt: draft.startsAt ? new Date(draft.startsAt).toISOString() : null,
    endsAt: draft.endsAt ? new Date(draft.endsAt).toISOString() : null,
    maxRedemptions: countOrNull(draft.maxRedemptions),
    maxPerCustomer: countOrNull(draft.maxPerCustomer),
    active: draft.active,
  };
}

function money(raw: string) {
  const value = Number(raw);
  if (!Number.isFinite(value) || value <= 0) return false;
  return /^\d+(\.\d{1,2})?$/.test(raw.trim());
}

function blankToNull(value: string) {
  const trimmed = value.trim();
  return trimmed.length === 0 ? null : trimmed;
}

function countOrNull(value: string) {
  const trimmed = value.trim();
  if (!trimmed || !/^\d+$/.test(trimmed)) return null;
  const parsed = Number(trimmed);
  return parsed > 0 ? parsed : null;
}

function trimMoney(value: string) {
  return value.replace(/\.00$/, "");
}

function toLocalInput(value: string | null) {
  if (!value) return "";
  const date = new Date(value);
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
