import { describe, expect, it } from "vitest";
import type { InventoryProduct } from "@/libs/utils/inventoryUtils/model";
import {
  canOpenRacks,
  composeRack,
  groupByLocation,
  hasLocation,
  matchesRack,
  normalizeRack,
  racksAccess,
  rackZone,
  unassignedProducts,
} from "./model";

function product(
  patch: Partial<InventoryProduct> & Pick<InventoryProduct, "productId" | "name">,
): InventoryProduct {
  return {
    marketer: null,
    composition: null,
    form: null,
    pack: null,
    type: null,
    reorderLevel: 20,
    rack: null,
    rackAlt: null,
    batches: [],
    ...patch,
  };
}

describe("rack placement", () => {
  it("composes a rack, shelf, and bin", () => {
    expect(composeRack("a", "3", "12")).toBe("A3-12");
    expect(composeRack("A", "", "")).toBe("A");
    expect(composeRack("  ", "1", "2")).toBe("");
  });

  it("groups empty registry racks and lists products with no primary code", () => {
    const placed = product({ productId: "DR100", name: "Crocin", rack: "A1" });
    const loose = product({ productId: "DR80", name: "Drops" });
    expect(groupByLocation([placed, loose], ["B2", "A1"]).map((group) => group.code)).toEqual([
      "A1",
      "B2",
    ]);
    expect(groupByLocation([placed, loose], ["B2"])[0]?.items).toEqual([placed]);
    expect(unassignedProducts([placed, loose])).toEqual([loose]);
  });

  it("opens racks for an owner or a read key, and builds access from missing keys", () => {
    expect(canOpenRacks("owner", undefined)).toBe(true);
    expect(canOpenRacks("staff", undefined)).toBe(false);
    expect(canOpenRacks("staff", ["racks:read"])).toBe(true);
    expect(canOpenRacks(null, ["other"])).toBe(false);
    expect(racksAccess("owner", undefined)).toEqual({ create: true, update: true, export: true });
    expect(racksAccess("staff", undefined)).toEqual({
      create: false,
      update: false,
      export: false,
    });
    expect(racksAccess("staff", ["racks:create", "racks:export"])).toEqual({
      create: true,
      update: false,
      export: true,
    });
  });

  it("normalizes codes, zones, and location matches", () => {
    expect(normalizeRack(null)).toBe("");
    expect(normalizeRack(" a1 ")).toBe("A1");
    expect(rackZone("A3-12")).toBe("A");
    expect(rackZone("12-3")).toBe("12");
    expect(rackZone("-x")).toBe("-X");
    expect(rackZone("  ")).toBe("");
    expect(hasLocation({ rack: "  " })).toBe(false);
    expect(hasLocation({ rack: null })).toBe(false);
    expect(hasLocation({ rack: "A" })).toBe(true);
    const named = product({
      productId: "DR1",
      name: "Crocin",
      composition: "Para",
      marketer: "GSK",
      rack: "A1",
      rackAlt: "B2",
    });
    const bare = product({ productId: "DR2", name: "Drops" });
    expect(matchesRack(named, "  ")).toBe(true);
    expect(matchesRack(named, "para")).toBe(true);
    expect(matchesRack(named, "gsk")).toBe(true);
    expect(matchesRack(named, "b2")).toBe(true);
    expect(matchesRack(bare, "salt")).toBe(false);
    expect(groupByLocation([named], ["", "A1", "a1", "C9"]).map((group) => group.code)).toEqual([
      "A1",
      "C9",
    ]);
  });
});
