import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import type { InventoryProduct } from "@/libs/utils/inventoryUtils/model";
import type { Offer } from "@/libs/utils/offersUtils/model";
import type { CartLine, StockWarning } from "@/libs/utils/billingUtils/model";
import { batchLabel } from "../../billingView";
import { BillingCart, smallCell } from ".";

const offer: Offer = {
  id: "OFR-001",
  title: "Ten percent",
  code: "TEN",
  type: "pct",
  value: "10.00",
  scope: "all",
  target: null,
  active: true,
  itemCount: 1,
};

const product: InventoryProduct = {
  productId: "med-a",
  name: "Crocin Advance",
  marketer: "GSK",
  composition: "Paracetamol",
  form: "Tablet",
  pack: "Strip",
  type: "Tablet",
  reorderLevel: 1,
  rack: null,
  rackAlt: null,
  batches: [
    { batchNo: "B1", expiry: "2027-06", qty: 5, rate: "10.00", mrp: "30.00", gst: 12 },
    { batchNo: "B2", expiry: "2027-08", qty: 2, rate: "8.00", mrp: "20.00", gst: null },
  ],
};

const line: CartLine = {
  key: "line-1",
  productId: "med-a",
  batchNo: "B1",
  qty: 2,
  discountType: "percent",
  discountValue: 5,
};

function renderCart(
  overrides: Partial<{
    lines: CartLine[];
    products: InventoryProduct[];
    offers: Offer[];
    qtyDraft: Record<string, string>;
    loading: boolean;
    notice: string | null;
    discountFault: { source: string; tick: number } | null;
    stock: StockWarning | null;
    cost: boolean;
    interstate: boolean;
    onRate: (line: CartLine, rate: "purchase" | "mrp") => void;
  }> = {},
) {
  const onSplit = vi.fn();
  const onChooseBatch = vi.fn();
  const onQtyChange = vi.fn();
  const onQtyBlur = vi.fn();
  const onQtyKey = vi.fn();
  const onLooseChange = vi.fn();
  const onDiscountType = vi.fn();
  const onDiscountValue = vi.fn();
  const onRate = overrides.onRate ?? vi.fn();
  const onRemove = vi.fn();
  render(
    <BillingCart
      lines={overrides.lines ?? [line]}
      products={overrides.products ?? [product]}
      offers={overrides.offers ?? [offer]}
      qtyDraft={overrides.qtyDraft ?? {}}
      units={overrides.lines ? overrides.lines.reduce((sum, item) => sum + item.qty, 0) : 2}
      loading={overrides.loading ?? false}
      notice={overrides.notice ?? null}
      discountFault={overrides.discountFault}
      stock={overrides.stock ?? null}
      onSplit={onSplit}
      onChooseBatch={onChooseBatch}
      onQtyChange={onQtyChange}
      onQtyBlur={onQtyBlur}
      onQtyKey={onQtyKey}
      onLooseChange={onLooseChange}
      onDiscountType={onDiscountType}
      onDiscountValue={onDiscountValue}
      onRate={onRate}
      onRemove={onRemove}
      cost={overrides.cost}
      interstate={overrides.interstate}
    />,
  );
  return {
    onSplit,
    onChooseBatch,
    onQtyChange,
    onQtyBlur,
    onQtyKey,
    onDiscountType,
    onDiscountValue,
    onRate,
    onRemove,
  };
}

describe("BillingCart", () => {
  afterEach(() => cleanup());
  it("shows the whole tax as IGST for a buyer in another state", () => {
    renderCart({ cost: true, interstate: true, lines: [{ ...line, rate: "purchase" }] });
    expect(screen.getByRole("columnheader", { name: "IGST" })).toBeTruthy();
    expect(screen.queryByRole("columnheader", { name: "SGST" })).toBeNull();
    // Two packs at ₹11.20 hold ₹2.40 of tax, in the IGST cell and in the GST cell.
    expect(screen.getAllByText("₹2.40")).toHaveLength(2);
    cleanup();
    renderCart({ interstate: true, lines: [{ ...line, batchNo: null }] });
    expect(screen.getAllByRole("columnheader")).toHaveLength(13);
  });

  it("prices a hospital row from the purchase rate and hides offers", () => {
    const onRate = vi.fn();
    renderCart({ cost: true, offers: [], onRate });
    expect(screen.getByText("Rate")).toBeTruthy();
    expect(screen.queryByText("Offer")).toBeNull();
    expect(screen.queryByText("Ten percent")).toBeNull();
    expect((screen.getByLabelText("Rate for Crocin Advance") as HTMLSelectElement).value).toBe(
      "purchase",
    );
    expect(screen.queryByLabelText("Special discount for Crocin Advance")).toBeNull();
    fireEvent.change(screen.getByLabelText("Rate for Crocin Advance"), {
      target: { value: "mrp" },
    });
    expect(onRate).toHaveBeenCalledWith(line, "mrp");
    cleanup();
    renderCart({
      cost: true,
      offers: [],
      lines: [{ ...line, rate: "mrp", discountType: "none", discountValue: 0 }],
    });
    expect(screen.getByLabelText("Special discount for Crocin Advance")).toBeTruthy();
    expect(screen.getByText("₹30.00")).toBeTruthy();
    cleanup();
    renderCart({
      cost: true,
      offers: [],
      lines: [{ ...line, productId: "missing", rate: "purchase" }],
    });
    expect(screen.getAllByText("—").length).toBeGreaterThan(0);
  });
  it("prices a chosen batch, edits the row, and removes it", () => {
    expect(smallCell.startsWith("h-8")).toBe(true);
    const handlers = renderCart({ qtyDraft: { "line-1": "9" } });
    expect(screen.getByText("med-a").parentElement?.className).toContain("whitespace-normal");
    expect(screen.getByText("Batch").className).toContain("min-w-[280px]");
    const batchSelect = screen.getByLabelText("Batch for Crocin Advance");
    expect(batchSelect).toHaveProperty("title", batchLabel(product.batches[0]!));
    expect(screen.getByRole("option", { name: batchLabel(product.batches[0]!) })).toHaveProperty(
      "title",
      batchLabel(product.batches[0]!),
    );
    expect(screen.getByText("Amount").className).toContain("right-10");
    expect(
      screen.getByRole("button", { name: "Remove Crocin Advance" }).closest("td")?.className,
    ).toContain("right-0");
    expect(screen.getByText("Ten percent")).toBeTruthy();
    expect(screen.getByText(/Rows 1 · Units 2/)).toBeTruthy();
    expect(screen.getByText("F3 search · Tab next cell · +/− quantity")).toBeTruthy();
    const qty = screen.getByLabelText("Quantity for Crocin Advance") as HTMLInputElement;
    expect(qty.value).toBe("9");
    expect(qty.className).toContain("h-8");
    fireEvent.change(qty, { target: { value: "3" } });
    fireEvent.blur(qty);
    fireEvent.keyDown(qty, { key: "Enter" });
    fireEvent.change(screen.getByLabelText("Batch for Crocin Advance"), {
      target: { value: "B1" },
    });
    fireEvent.change(screen.getByLabelText("Special discount for Crocin Advance"), {
      target: { value: "flat" },
    });
    fireEvent.change(screen.getByLabelText("Special value for Crocin Advance"), {
      target: { value: "1" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Remove Crocin Advance" }));
    expect(handlers.onQtyChange).toHaveBeenCalledWith(line, "3");
    expect(handlers.onQtyBlur).toHaveBeenCalledWith("line-1");
    expect(handlers.onQtyKey).toHaveBeenCalled();
    expect(handlers.onChooseBatch).toHaveBeenCalledWith(line, "B1");
    expect(handlers.onDiscountType).toHaveBeenCalledWith(line, "flat");
    expect(handlers.onDiscountValue).toHaveBeenCalledWith(line, 1);
    expect(handlers.onRemove).toHaveBeenCalledWith("line-1");
    cleanup();
    renderCart({
      discountFault: { source: "line-1", tick: 1 },
      notice: "Staff can give up to 10% off. Enter 10 or less.",
    });
    expect(screen.getByLabelText("Special value for Crocin Advance").className).toContain(
      "pd-shake-odd",
    );
    expect(screen.getByLabelText("Special value for Crocin Advance").className).toContain(
      "focus:border-rose",
    );
    expect(screen.getByLabelText("Special discount for Crocin Advance").className).toContain(
      "pd-shake-odd",
    );
    expect(screen.getByLabelText("Special discount for Crocin Advance").className).toContain(
      "!w-20",
    );
    cleanup();
    const loose: InventoryProduct = {
      ...product,
      sellLoose: true,
      unitsPerPack: 10,
      batches: [{ ...product.batches[0]!, looseQty: 2 }],
    };
    renderCart({ products: [loose] });
    expect((screen.getByLabelText("Loose for Crocin Advance") as HTMLInputElement).value).toBe("");
    fireEvent.change(screen.getByLabelText("Loose for Crocin Advance"), {
      target: { value: "2" },
    });
  });

  it("shows the rack beside the product id in extra-small type", () => {
    renderCart();
    expect(screen.queryByText("A1")).toBeNull();
    cleanup();
    renderCart({ products: [{ ...product, rack: "A1", rackAlt: "B2" }] });
    expect(screen.getByText("A1 · B2").className).toContain("text-xs");
  });

  it("shows an empty bill, a stock split, and rows that cannot be priced", () => {
    render(
      <BillingCart
        lines={[]}
        products={[]}
        offers={[]}
        qtyDraft={{}}
        units={0}
        loading
        notice="Saved item missing"
        stock={null}
        onSplit={vi.fn()}
        onChooseBatch={vi.fn()}
        onQtyChange={vi.fn()}
        onQtyBlur={vi.fn()}
        onQtyKey={vi.fn()}
        onDiscountType={vi.fn()}
        onDiscountValue={vi.fn()}
        onRemove={vi.fn()}
      />,
    );
    expect(screen.getByText("No items in this bill")).toBeTruthy();
    expect(screen.getByText(/Loading stock/)).toBeTruthy();
    expect(screen.getByText("Saved item missing")).toBeTruthy();
    cleanup();

    const unknown: CartLine = {
      key: "line-x",
      productId: "missing",
      batchNo: null,
      qty: 1,
      discountType: "none",
      discountValue: 0,
    };
    const unpriced: CartLine = { ...line, key: "line-2", batchNo: "B2", discountType: "none" };
    const handlers = renderCart({
      lines: [unknown, unpriced],
      offers: [],
      notice: null,
      stock: { key: "line-2", message: "Only 2 in this batch", lines: [unpriced] },
    });
    expect(screen.getAllByText("missing").length).toBeGreaterThan(0);
    expect(screen.getAllByText("—").length).toBeGreaterThan(0);
    expect(screen.getByRole("option", { name: "Choose batch" })).toBeTruthy();
    expect((screen.getAllByLabelText(/Special value/)[0] as HTMLInputElement).disabled).toBe(true);
    fireEvent.click(screen.getByRole("button", { name: "Split" }));
    expect(handlers.onSplit).toHaveBeenCalled();
    cleanup();

    renderCart({
      stock: { key: "line-1", message: "Only 5 in stock", lines: null },
      notice: "Staff can give up to 10% off. Enter 10 or less.",
    });
    expect(screen.getByText("Only 5 in stock")).toBeTruthy();
    expect(screen.getByText(/Staff can give up to 10%/)).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Split" })).toBeNull();
  });
});
