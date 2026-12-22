import { displayDate } from "@/libs/utils/dateUtils";
import { inr } from "@/libs/utils/moneyUtils";

export type SaleChannel = "counter" | "online";

export type SaleRow = {
  type?: "sale" | "return";
  number: string;
  patientName: string;
  patientPhone: string;
  tender: string | null;
  tenderReference?: string | null;
  channel: string;
  soldAt: string;
  items?: number;
  payable: string;
};

export type SaleLine = {
  position: number;
  productId: string | null;
  name: string;
  composition: string | null;
  batchNo: string;
  expiry: string;
  qty: number;
  returnedQty: number | null;
  mrp: string | null;
  unitPrice: string | null;
  gst: number | null;
  hsn?: string | null;
  amount: string;
  looseQty?: number;
  returnedLooseQty?: number | null;
  looseUnitPrice?: string | null;
};

export type SaleDocument = {
  number: string;
  channel: string;
  patientName: string;
  patientPhone: string;
  prescribedBy: string | null;
  prescriptionNumber: string | null;
  tender: string | null;
  tenderReference?: string | null;
  billedBy?: string | null;
  soldAt: string;
  subtotal: string;
  discount: string;
  fee: string;
  payable: string;
  extraType: string | null;
  extraValue: string | null;
  extraAmount: string | null;
  lines: SaleLine[];
};

export type SaleReturnLine = {
  position: number;
  billPosition: number;
  productId: string;
  name: string;
  batchNo: string;
  qty: number;
  looseQty?: number;
  amount: string;
};

export type SaleReturn = {
  number: string;
  billNumber: string;
  patientName: string;
  patientPhone: string;
  amount: string;
  lines: SaleReturnLine[];
};

export type SaleList = {
  bills: SaleRow[];
  salesThisMonth?: string;
  returnsThisMonth?: string;
  netThisMonth?: string;
  page?: number;
  size?: number;
  total?: number;
};

export type SaleOne = {
  bill: SaleDocument | null;
  saleReturn?: SaleReturn | null;
};

export type SaleReturnBody = {
  saleReturn: SaleReturn;
};

export function canOpenSales(role: string | null | undefined, permissions: string[] | undefined) {
  return role === "owner" || (permissions ?? []).includes("sales:read");
}

export function canReturnSale(role: string | null | undefined, permissions: string[] | undefined) {
  return role === "owner" || (permissions ?? []).includes("sales:return");
}

export function channelLabel(channel: SaleChannel | string | null | undefined) {
  if (channel === "online") return "Online";
  if (channel === "hospital") return "Hospital";
  return "Counter";
}

export function channelTone(channel: SaleChannel | string | null | undefined) {
  if (channel === "online") return "blue";
  if (channel === "hospital") return "teal";
  return "gray";
}

export function tenderTone(mode: string | null | undefined) {
  if (mode === "udhaar") return "amber";
  if (mode === "card" || mode === "upi") return "blue";
  if (mode === "cod") return "teal";
  if (mode === "return") return "rose";
  return "gray";
}

export function payLabel(mode: string | null | undefined) {
  if (mode === "cash") return "Cash";
  if (mode === "udhaar") return "Udhaar";
  if (mode === "card") return "Card";
  if (mode === "upi") return "UPI";
  if (mode === "cod") return "Cash on delivery";
  if (mode === "return") return "Return";
  return "—";
}

export const SALE_TENDERS = ["cash", "udhaar", "card", "upi", "cod", "return"] as const;

export const SALE_PERIODS = [
  { key: "1", label: "1 day" },
  { key: "2", label: "2 days" },
  { key: "3", label: "3 days" },
  { key: "7", label: "7 days" },
  { key: "30", label: "30 days" },
  { key: "custom", label: "Custom" },
] as const;

export function shiftDay(day: string, delta: number) {
  const [year, month, date] = day.split("-").map(Number);
  return new Date(Date.UTC(year, month - 1, date + delta)).toISOString().slice(0, 10);
}

export function salePeriodRange(days: number, today: string) {
  return { from: shiftDay(today, 1 - days), to: today };
}

export function salePeriod(from: string, to: string, today: string) {
  for (const days of [1, 2, 3, 7, 30]) {
    const range = salePeriodRange(days, today);
    if (range.from === from && range.to === to) return String(days);
  }
  return "custom";
}

export function visibleBills(
  rows: SaleRow[],
  query: string,
  channel: string,
  from: string,
  to: string,
) {
  return filterSales(rows, query).filter((row) => {
    if (channel && row.channel !== channel) return false;
    const day = row.soldAt.slice(0, 10);
    if (from && day < from) return false;
    if (to && day > to) return false;
    return true;
  });
}

export function filterSales(rows: SaleRow[], query: string): SaleRow[] {
  const needle = query.trim().toLowerCase();
  if (!needle) return rows;
  const compactNeedle = compact(needle);
  const digitNeedle = digits(needle);
  return rows.filter((row) => {
    if (compactNeedle && compact(row.number).includes(compactNeedle)) return true;
    if (compactNeedle && compact(row.patientName).includes(compactNeedle)) return true;
    if (digitNeedle && digits(row.patientPhone).includes(digitNeedle)) return true;
    return (
      (row.tender ?? "").toLowerCase().includes(needle) ||
      payLabel(row.tender).toLowerCase().includes(needle)
    );
  });
}

function compact(value: string) {
  return value.toLowerCase().replace(/[\s-]+/g, "");
}

function digits(value: string) {
  return value.replace(/\D/g, "");
}

export function inr2(amount: string | number) {
  return inr(amount);
}

export function saleDate(iso: string) {
  return displayDate(iso);
}

export function refundAmount(
  lines: Pick<
    SaleLine,
    | "position"
    | "qty"
    | "unitPrice"
    | "returnedQty"
    | "looseQty"
    | "returnedLooseQty"
    | "looseUnitPrice"
  >[],
  extraAmount: string,
  requested: { position: number; qty: number; looseQty?: number }[],
) {
  const ordered = [...lines].sort((left, right) => left.position - right.position);
  const nets = ordered.map(lineNetPaise);
  const shares = extraShares(nets, toPaise(extraAmount));
  const payable = new Map(
    ordered.map((line, index) => [line.position, nets[index] - shares[index]]),
  );
  let total = 0;
  for (const request of requested) {
    const line = ordered.find((item) => item.position === request.position);
    const tablets = request.looseQty ?? 0;
    if (!line || (request.qty < 1 && tablets < 1)) continue;
    total += partRefund(line, payable.get(line.position) as number, request.qty, tablets);
  }
  return fromPaise(total);
}

export function returnDraft(
  lines: SaleLine[],
  qty: Record<number, string>,
  extraAmount: string,
  tablets: Record<number, string> = {},
) {
  const rows = lines.map((line) => {
    const remaining = line.qty - (line.returnedQty ?? 0);
    const looseRemaining = (line.looseQty ?? 0) - (line.returnedLooseQty ?? 0);
    const parsed = parseCount(qty[line.position]);
    const looseParsed = parseCount(tablets[line.position]);
    const stripsOk = Number.isInteger(parsed) && parsed >= 0 && parsed <= remaining;
    const looseOk =
      Number.isInteger(looseParsed) && looseParsed >= 0 && looseParsed <= looseRemaining;
    return {
      position: line.position,
      qty: Number.isInteger(parsed) ? parsed : 0,
      looseQty: Number.isInteger(looseParsed) ? looseParsed : 0,
      ok: stripsOk && looseOk,
    };
  });
  const active = rows.filter((row) => row.ok && (row.qty > 0 || row.looseQty > 0));
  const ready = rows.every((row) => row.ok) && active.length > 0;
  return {
    rows,
    ready,
    amount: ready
      ? refundAmount(
          lines,
          extraAmount,
          active.map((row) => ({ position: row.position, qty: row.qty, looseQty: row.looseQty })),
        )
      : "0.00",
  };
}

export function returnBlockReason(
  lines: SaleLine[],
  qty: Record<number, string>,
  extraAmount: string,
  tablets: Record<number, string> = {},
): string | null {
  const draft = returnDraft(lines, qty, extraAmount, tablets);
  if (draft.ready) return null;
  if (
    draft.rows.some(
      (row) =>
        !row.ok &&
        ((qty[row.position] ?? "").trim() !== "" || (tablets[row.position] ?? "").trim() !== ""),
    )
  ) {
    return "Return quantity cannot be more than what was sold on this bill.";
  }
  return "Enter how many units to return.";
}

function lineNetPaise(line: Pick<SaleLine, "qty" | "unitPrice" | "looseQty" | "looseUnitPrice">) {
  const strips = toPaise(line.unitPrice ?? "0") * line.qty;
  const loose = line.looseQty ?? 0;
  if (loose === 0 || !line.looseUnitPrice) return strips;
  return strips + toPaise(line.looseUnitPrice) * loose;
}

function partRefund(
  line: Pick<
    SaleLine,
    "qty" | "unitPrice" | "returnedQty" | "looseQty" | "returnedLooseQty" | "looseUnitPrice"
  >,
  linePayable: number,
  takeStrips: number,
  takeTablets: number,
) {
  const tablets = line.looseQty ?? 0;
  if (tablets === 0 || !line.looseUnitPrice) {
    return unitRefund(linePayable, line.qty, line.returnedQty ?? 0, takeStrips);
  }
  const stripPrice = toPaise(line.unitPrice ?? "0");
  const tabletPrice = toPaise(line.looseUnitPrice);
  const weight = stripPrice * line.qty + tabletPrice * tablets;
  const stripShare = weight === 0 ? 0 : Math.trunc((linePayable * stripPrice * line.qty) / weight);
  const tabletShare = linePayable - stripShare;
  let sum = 0;
  if (takeStrips > 0) {
    sum += unitRefund(stripShare, line.qty, line.returnedQty ?? 0, takeStrips);
  }
  if (takeTablets > 0) {
    sum += unitRefund(tabletShare, tablets, line.returnedLooseQty ?? 0, takeTablets);
  }
  return sum;
}

function parseCount(raw: string | undefined) {
  const text = raw ?? "";
  if (text === "") return 0;
  return /^\d+$/.test(text) ? Number(text) : Number.NaN;
}

function extraShares(nets: number[], extra: number) {
  const shares = nets.map(() => 0);
  const positive: number[] = [];
  let billNet = 0;
  nets.forEach((net, index) => {
    if (net > 0) {
      positive.push(index);
      billNet += net;
    }
  });
  if (positive.length === 0 || extra === 0) return shares;
  let given = 0;
  for (let index = 0; index < positive.length - 1; index += 1) {
    const line = positive[index];
    const share = divideHalfUp(extra * nets[line], billNet);
    shares[line] = share;
    given += share;
  }
  const last = positive[positive.length - 1];
  shares[last] = extra - given;
  return shares;
}

function unitRefund(linePayable: number, qty: number, already: number, take: number) {
  const base = Math.floor(linePayable / qty);
  const remainder = linePayable - base * qty;
  let sum = 0;
  for (let index = already; index < already + take; index += 1) {
    sum += base + (index < remainder ? 1 : 0);
  }
  return sum;
}

function divideHalfUp(numerator: number, denominator: number) {
  const negative = numerator < 0;
  const value = Math.abs(numerator);
  const base = Math.floor(value / denominator);
  const bump = (value % denominator) * 2 >= denominator ? 1 : 0;
  return negative ? -(base + bump) : base + bump;
}

function toPaise(value: string) {
  const negative = value.startsWith("-");
  const [whole, frac = ""] = value.replace("-", "").split(".");
  const paise = Number(whole) * 100 + Number((frac + "00").slice(0, 2));
  return negative ? -paise : paise;
}

function fromPaise(paise: number) {
  const sign = paise < 0 ? "-" : "";
  const abs = Math.abs(paise);
  return `${sign}${Math.floor(abs / 100)}.${String(abs % 100).padStart(2, "0")}`;
}
