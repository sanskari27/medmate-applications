import { describe, expect, it } from "vitest";
import { draftFrom, emptyDraft, emptyFilters, productBody, rowMeta, type Draft } from "./model";

describe("catalog drafts", () => {
  it("starts a drug draft with no filters", () => {
    expect(emptyFilters.kind).toBe("drug");
    expect(emptyDraft("drug").prescriptionRequired).toBe(false);
    expect(emptyDraft("drug").looselySellable).toBe(false);
    expect(emptyDraft("drug").fields.qtyUnit).toBe("count");
    expect(emptyDraft("fmcg").fields.productId).toBe("");
  });

  it("copies a product into a draft", () => {
    const drug = draftFrom("drug", {
      productId: "d1",
      productName: null,
      displayName: "Shown",
      prescriptionRequired: true,
      categories: ["pain", null],
      ingredients: [null, { name: "Para", amount: 5 }],
      uses: "not-a-list",
    });
    expect(drug.fields.productId).toBe("d1");
    expect(drug.fields.productName).toBe("");
    expect(drug.prescriptionRequired).toBe(true);
    expect(drug.texts.categories).toEqual(["pain", ""]);
    expect(drug.objects.ingredients?.[1]?.name).toBe("Para");
    expect(draftFrom("drug", { prescriptionRequired: false }).prescriptionRequired).toBe(false);
    expect(
      draftFrom("drug", { looselySellable: true, packagingType: "Strip" }).looselySellable,
    ).toBe(true);
    expect(draftFrom("drug", { qtyUnit: null }).fields.qtyUnit).toBe("count");
    expect(draftFrom("drug", { qtyUnit: "ml" }).fields.qtyUnit).toBe("ml");
    expect(draftFrom("fmcg", { highlights: ["soft"] }).texts.highlights).toEqual(["soft"]);
    expect(
      draftFrom("fmcg", { looselySellable: true, packagingType: "Bottle", qtyUnit: "ml" })
        .looselySellable,
    ).toBe(true);
    expect(draftFrom("fmcg", { qtyUnit: "kg" }).fields.qtyUnit).toBe("kg");
  });

  it("rejects an invalid product and keeps a valid one", () => {
    const blank = emptyDraft("drug");
    expect(productBody("drug", { ...blank, fields: {} }).error).toBe("Product is not valid");
    const longId = emptyDraft("drug");
    longId.fields.productId = "x".repeat(81);
    longId.fields.productName = "Name";
    expect(productBody("drug", longId).error).toBe("Product is not valid");
    const unnamed = emptyDraft("drug");
    unnamed.fields.productId = "d1";
    expect(productBody("drug", unnamed).error).toBe("Product is not valid");

    const drug = filled("drug");
    delete drug.fields.marketerName;
    delete drug.texts.categories;
    delete drug.objects.ingredients;
    drug.fields.displayName = "Shown";
    drug.fields.mrp = "12";
    drug.fields.qtyAmount = "nope";
    expect(productBody("drug", drug).error).toBe("Product is not valid");
    drug.fields.qtyAmount = "";
    drug.fields.mrp = "12";
    expect(productBody("drug", drug).body?.categories).toEqual([]);
    drug.fields.marketerName = " Ada ";
    drug.texts.categories = [" pain "];
    drug.objects.ingredients = [{ name: "Para", strength: " ", amount: "2", unit: "" }];
    const saved = productBody("drug", drug);
    expect(saved.body).toMatchObject({
      productId: "d1",
      productName: "Name",
      displayName: "Shown",
      prescriptionRequired: false,
      looselySellable: false,
      qtyUnit: "count",
      mrp: 12,
      marketerName: "Ada",
      categories: ["pain"],
    });

    drug.texts.categories = [" "];
    expect(productBody("drug", drug).error).toBe("Product is not valid");
    drug.texts.categories = Array.from({ length: 201 }, () => "a");
    expect(productBody("drug", drug).error).toBe("Product is not valid");
    drug.texts.categories = [];
    drug.objects.ingredients = Array.from({ length: 201 }, () => ({ name: "A" }));
    expect(productBody("drug", drug).error).toBe("Product is not valid");
    drug.objects.ingredients = [{ name: " ", amount: "" }];
    expect(productBody("drug", drug).error).toBe("Product is not valid");
    drug.objects.ingredients = [{ name: "Para", amount: "nope" }];
    expect(productBody("drug", drug).error).toBe("Product is not valid");
    drug.objects.ingredients = [{ name: "Para", amount: "" }];
    expect(productBody("drug", drug).body?.ingredients).toEqual([{ name: "Para" }]);

    const missingName = filled("drug");
    delete missingName.fields.displayName;
    expect(productBody("drug", missingName).body?.displayName).toBeUndefined();

    const fmcg = filled("fmcg");
    fmcg.fields.displayName = "";
    fmcg.fields.packagingType = "Bottle";
    fmcg.fields.qtyUnit = "ml";
    fmcg.looselySellable = true;
    expect(productBody("fmcg", fmcg).body?.prescriptionRequired).toBeUndefined();
    expect(productBody("fmcg", fmcg).body).toMatchObject({
      packagingType: "Bottle",
      qtyUnit: "ml",
      looselySellable: true,
    });
    expect(rowMeta("d1", "Ada")).toBe("d1 · Ada");
    expect(rowMeta("d1", null)).toBe("d1");
  });
});

function filled(kind: "drug" | "fmcg"): Draft {
  const draft = emptyDraft(kind);
  draft.fields.productId = "d1";
  draft.fields.productName = "Name";
  return draft;
}
