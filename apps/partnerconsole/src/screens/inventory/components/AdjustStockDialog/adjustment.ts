import type {
  AdjustmentPayload,
  AdjustReason,
  InventoryBatch,
} from "@/libs/utils/inventoryUtils/model";
import { batchExpired, lineComplete, type DraftLine } from "@/libs/utils/purchasesUtils/model";

export type AdjustLine = DraftLine & {
  looseQty: string;
  loose: boolean;
  batches: InventoryBatch[];
};

const whole = /^\d+$/;

function changed(line: AdjustLine) {
  const batch = line.batches.find((row) => row.batchNo === line.batchNo)!;
  return {
    ...(line.expiry !== batch.expiry ? { expiry: line.expiry } : {}),
    ...(Number(line.rate) !== Number(batch.rate) ? { rate: Number(line.rate) } : {}),
    ...(Number(line.mrp) !== Number(batch.mrp) ? { mrp: Number(line.mrp) } : {}),
    ...(line.gst !== String(batch.gst ?? "") ? { gst: Number(line.gst) } : {}),
  };
}

/** The first thing to put right, or null when the server can take the lines. */
export function adjustProblem(
  reason: AdjustReason,
  lines: AdjustLine[],
  today = new Date(),
): string | null {
  if (lines.length === 0) return "Add at least one medicine.";
  const seen = new Set<string>();
  for (const line of lines) {
    if (!line.batchNo.trim()) return `Enter the batch for ${line.name}.`;
    const batch = `${line.productId} ${line.batchNo.trim().toLowerCase()}`;
    if (seen.has(batch)) return `Batch ${line.batchNo.trim()} of ${line.name} is on two lines.`;
    seen.add(batch);
    if (reason === "opening") {
      if (!lineComplete(line)) {
        return `Enter the expiry, quantity, rate, MRP and GST for ${line.name}.`;
      }
      if (batchExpired(line.expiry, today)) {
        return "Batch is expired. Enter an expiry of this month or later.";
      }
    } else if (reason === "correction") {
      // The batch gives valid values for the fields that stay the same.
      if (!lineComplete({ ...line, qty: "1", freeQty: "0", gst: line.gst || "0" })) {
        return `Check the expiry, rate and MRP for ${line.name}.`;
      }
      if (Object.keys(changed(line)).length === 0) return `Change something for ${line.name}.`;
    } else if (!whole.test(line.qty) || (reason !== "count" && Number(line.qty) === 0)) {
      return `Enter the quantity for ${line.name}.`;
    } else if (reason === "count" && line.looseQty && !whole.test(line.looseQty)) {
      return `Enter the loose count for ${line.name}.`;
    }
  }
  return null;
}

export function adjustPayload(
  reason: AdjustReason,
  note: string,
  lines: AdjustLine[],
): AdjustmentPayload {
  return {
    reason,
    ...(note.trim() ? { note: note.trim() } : {}),
    lines: lines.map((line) => {
      const batch = { productId: line.productId, batchNo: line.batchNo.trim() };
      if (reason === "correction") return { ...batch, ...changed(line) };
      const qty = Number(line.qty);
      if (reason === "opening") {
        return {
          ...batch,
          expiry: line.expiry,
          qty,
          freeQty: Number(line.freeQty || "0"),
          rate: Number(line.rate),
          mrp: Number(line.mrp),
          gst: Number(line.gst),
        };
      }
      return reason === "count" && line.looseQty
        ? { ...batch, qty, looseQty: Number(line.looseQty) }
        : { ...batch, qty };
    }),
  };
}
