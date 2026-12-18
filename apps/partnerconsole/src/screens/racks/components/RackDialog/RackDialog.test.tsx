import { fireEvent, render, screen } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import type { InventoryProduct } from "@/libs/utils/inventoryUtils/model";
import { RackDialog } from "./RackDialog";

function product(
  patch: Partial<InventoryProduct> & Pick<InventoryProduct, "productId" | "name">,
): InventoryProduct {
  return {
    marketer: null,
    composition: null,
    form: null,
    pack: null,
    type: null,
    reorderLevel: 1,
    rack: null,
    rackAlt: null,
    batches: [{ batchNo: "B", expiry: "2027-01", qty: 3, rate: "1", mrp: "2" }],
    ...patch,
  };
}

const here = product({
  productId: "here",
  name: "Crocin",
  composition: "Para",
  rack: "A1",
  batches: [{ batchNo: "B", expiry: "2027-01", qty: 0, rate: "1", mrp: "2" }],
});
const salt = product({
  productId: "salt",
  name: "Drops",
  composition: "",
  marketer: "Cipla",
  rack: "B2",
  rackAlt: "C3",
});
const bare = product({ productId: "bare", name: "Plain", marketer: "" });
const ghost = product({ productId: "ghost", name: "Ghost" });

describe("RackDialog", () => {
  it("searches medicines, adds one, and opens a stocked item", () => {
    const onClose = vi.fn();
    const onAdd = vi.fn();
    const onProduct = vi.fn();
    const view = render(
      <RackDialog
        code="A1"
        items={[here]}
        products={[here, salt, bare, ghost]}
        canUpdate
        fault="Could not add"
        onClose={onClose}
        onAdd={onAdd}
        onProduct={onProduct}
      />,
    );
    expect(screen.getByText("Could not add")).toBeTruthy();
    expect(screen.getByText("1 item")).toBeTruthy();
    const search = screen.getByLabelText("Search medicine by name, salt, brand");
    fireEvent.change(search, { target: { value: "zzz" } });
    expect(screen.getByText(/No other medicine matches/)).toBeTruthy();
    fireEvent.change(search, { target: { value: "drops" } });
    fireEvent.click(screen.getByRole("button", { name: /Drops/ }));
    expect(onAdd).toHaveBeenCalledWith("salt");
    expect(screen.getByText(/now at B2 · C3/)).toBeTruthy();
    fireEvent.change(search, { target: { value: "plain" } });
    expect(screen.getByText(/· — · 3 in stock/)).toBeTruthy();
    fireEvent.change(search, { target: { value: "ghost" } });
    fireEvent.click(screen.getByRole("button", { name: /Ghost/ }));
    expect(onAdd).toHaveBeenCalledWith("ghost");
    expect(screen.getByText(/Crocin/).className).toContain("whitespace-normal");
    fireEvent.click(screen.getByRole("button", { name: /Crocin/ }));
    expect(onProduct).toHaveBeenCalledWith("here");
    fireEvent.click(screen.getByRole("button", { name: "Done" }));
    const dialog = screen.getByRole("dialog", { name: "Rack A1" });
    fireEvent.click(dialog);
    expect(onClose).toHaveBeenCalledOnce();
    fireEvent.click(dialog.parentElement as HTMLElement);
    expect(onClose).toHaveBeenCalledTimes(2);
    view.rerender(
      <RackDialog
        code="B2"
        items={[]}
        products={[bare]}
        canUpdate={false}
        fault=""
        onClose={onClose}
        onAdd={onAdd}
        onProduct={onProduct}
      />,
    );
    expect(screen.queryByLabelText("Search medicine by name, salt, brand")).toBeNull();
    expect(screen.getByText("0 items")).toBeTruthy();
    expect(screen.getByText("No medicines here yet. Search above to add some.")).toBeTruthy();
    view.rerender(
      <RackDialog
        code="B2"
        items={[product({ productId: "blank", name: "Blank", composition: "" })]}
        products={[bare]}
        canUpdate={false}
        fault=""
        onClose={onClose}
        onAdd={onAdd}
        onProduct={onProduct}
      />,
    );
    expect(screen.getByText("1 item")).toBeTruthy();
    expect(screen.getByText(/· —/)).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: /Blank/ }));
    expect(onProduct).toHaveBeenCalledWith("blank");
    fireEvent.click(screen.getByRole("button", { name: "Close" }));
    expect(onClose).toHaveBeenCalledTimes(3);
  });
});
