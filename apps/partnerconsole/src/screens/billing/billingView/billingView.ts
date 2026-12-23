import type { InventoryBatch, InventoryProduct } from "@/libs/utils/inventoryUtils/model";
import type { Offer } from "@/libs/utils/offersUtils/model";
import { inr } from "@/libs/utils/moneyUtils";
import {
  discountAmount,
  includedGst,
  priceLine,
  round2,
  sellableBatches,
  sellingBasis,
  type CartLine,
  type DiscountKind,
} from "@/libs/utils/billingUtils/model";

export function rupee(value: number) {
  return inr(round2(value));
}

/** Purchase rates are stored without GST. A hospital pays the rate plus GST, rounded as the server does. */
function hospitalPrice(batch: InventoryBatch) {
  const paise = Math.round(Number(batch.rate) * 100);
  return Math.round((paise * (100 + (batch.gst ?? 0))) / 100) / 100;
}

export function batchLabel(batch: InventoryBatch, cost = false, sellLoose = false) {
  const open = batch.looseQty ?? 0;
  const loose = sellLoose && open > 0 ? ` + ${open}` : "";
  return `${batch.batchNo} · ${batch.expiry} · ${batch.qty}${loose} · ${inr(cost ? hospitalPrice(batch) : batch.mrp)}`;
}

export function shortComposition(value: string | null | undefined) {
  const text = value?.trim() ?? "";
  if (!text) return "No composition";
  const first = text.split(/[+/,]/)[0]?.trim() || text;
  return first.length > 22 ? `${first.slice(0, 22)}…` : first;
}

export function lineFigures(
  line: CartLine,
  product: InventoryProduct | undefined,
  batch: InventoryBatch | null,
  offers: Offer[],
  basis: "mrp" | "cost" = "mrp",
) {
  if (!product || !batch || batch.gst == null) return null;
  const selling = basis === "cost" ? hospitalPrice(batch) : Number(batch.mrp);
  if (basis === "cost" && !(selling > 0)) return null;
  const priced = priceLine(basis === "cost" ? [] : offers, line.productId, selling, line.qty, {
    type: basis === "cost" ? "none" : line.discountType,
    value: basis === "cost" ? 0 : line.discountValue,
  });
  const loose = line.looseQty ?? 0;
  const pack = product.unitsPerPack ?? 0;
  const tabletPrice =
    product.sellLoose && loose > 0 && pack >= 2 ? round2(priced.unitPrice / pack) : 0;
  const tabletMrp = product.sellLoose && loose > 0 && pack >= 2 ? round2(priced.mrp / pack) : 0;
  const net = round2(priced.net + tabletPrice * loose);
  const tax = includedGst(net, batch.gst);
  return {
    ...priced,
    net,
    ...tax,
    gross: round2(priced.mrp * line.qty + tabletMrp * loose),
    rate: batch.gst,
  };
}

export function billTotals(
  lines: CartLine[],
  products: InventoryProduct[],
  offers: Offer[],
  billDiscount: { type: DiscountKind; value: number },
  basis: "mrp" | "cost" = "mrp",
  hospital = false,
) {
  let subtotal = 0;
  let offerSum = 0;
  let lineExtra = 0;
  let net = 0;
  let cgst = 0;
  let sgst = 0;
  let gst = 0;
  let units = 0;
  let floor = 0;
  for (const line of lines) {
    const product = products.find((item) => item.productId === line.productId);
    const batch =
      product && line.batchNo
        ? sellableBatches(product).find((item) => item.batchNo === line.batchNo)
        : null;
    const view = lineFigures(
      line,
      product,
      batch ?? null,
      offers,
      hospital ? sellingBasis(line, true) : basis,
    );
    if (!view) continue;
    subtotal += view.gross;
    offerSum += view.offerDiscount;
    lineExtra += view.extraDiscount;
    net += view.net;
    cgst += view.cgst;
    sgst += view.sgst;
    gst += view.gst;
    units += line.qty + (line.looseQty ?? 0);
    const rate = Number(batch?.rate);
    const pack = product?.unitsPerPack ?? 0;
    const loose = line.looseQty ?? 0;
    const stripCost = (Number.isFinite(rate) ? Math.max(0, rate) : 0) * line.qty;
    const tabletCost =
      product?.sellLoose && loose > 0 && pack >= 2 ? (Math.max(0, rate) / pack) * loose : 0;
    const cost = round2(stripCost + tabletCost);
    floor += Math.min(view.net, cost);
  }
  const netRounded = round2(net);
  const billOff = discountAmount(billDiscount, netRounded);
  const gstRounded = round2(gst);
  const payable = round2(netRounded - billOff);
  return {
    lines: lines.length,
    units,
    subtotal: round2(subtotal),
    offers: round2(offerSum),
    lineExtra: round2(lineExtra),
    billOff,
    savings: round2(offerSum + lineExtra + billOff),
    taxable: round2(Math.max(0, netRounded - gstRounded)),
    cgst: round2(cgst),
    sgst: round2(sgst),
    gst: gstRounded,
    payable,
    costFloor: round2(floor),
  };
}

export type BillTotals = ReturnType<typeof billTotals>;
