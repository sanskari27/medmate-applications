import { fireEvent, render, screen } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import type { InventoryProduct } from "@/libs/utils/inventoryUtils/model";
import { AssignLocations } from "./AssignLocations";

function invokeClick(element: HTMLElement) {
  const key = Object.keys(element).find((name) => name.startsWith("__reactProps$"));
  const props = key
    ? (element as unknown as Record<string, { onClick?: () => void }>)[key]
    : undefined;
  props?.onClick?.();
}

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
    batches: [{ batchNo: "B", expiry: "2027-01", qty: 4, rate: "1", mrp: "2" }],
    ...patch,
  };
}

const loose = product({ productId: "loose", name: "Drops", composition: "" });
const placed = product({
  productId: "placed",
  name: "Crocin",
  composition: "Para",
  rack: "A1",
  rackAlt: "B2",
  batches: [{ batchNo: "B", expiry: "2027-01", qty: 0, rate: "1", mrp: "2" }],
});

describe("AssignLocations", () => {
  it("assigns one row, a selection, and the empty filters", async () => {
    const onSave = vi.fn(async (): Promise<string | null> => null);
    const onBulk = vi.fn(async (): Promise<string | null> => null);
    const view = render(
      <AssignLocations
        products={[loose, placed]}
        query=""
        canUpdate
        fault="server fault"
        onSave={onSave}
        onBulk={onBulk}
      />,
    );
    expect(screen.getByText("server fault")).toBeTruthy();
    const assign = screen.getByRole("button", { name: /Assign to/ });
    invokeClick(assign);
    expect(onBulk).not.toHaveBeenCalled();
    expect(screen.getAllByText("—").length).toBeGreaterThan(0);
    expect(screen.queryByText("Crocin")).toBeNull();
    fireEvent.click(screen.getByRole("button", { name: /Assign to/ }));
    fireEvent.click(screen.getByRole("checkbox", { name: "Select all shown" }));
    fireEvent.click(screen.getByRole("checkbox", { name: "Select all shown" }));
    fireEvent.click(screen.getByRole("checkbox", { name: "Select Drops" }));
    fireEvent.click(screen.getByRole("checkbox", { name: "Select Drops" }));
    fireEvent.change(screen.getByLabelText("Rack"), { target: { value: "a" } });
    fireEvent.change(screen.getByLabelText("Shelf"), { target: { value: "3" } });
    fireEvent.change(screen.getByLabelText("Bin"), { target: { value: "12" } });
    expect(screen.getByText("A3-12")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: /Assign to/ }));
    expect(onBulk).not.toHaveBeenCalled();
    fireEvent.click(screen.getByRole("button", { name: "Use A3-12" }));
    fireEvent.change(screen.getByLabelText("Location for Drops"), { target: { value: "b9" } });
    fireEvent.click(screen.getByRole("button", { name: "Save" }));
    expect(await screen.findByText("Drops → B9")).toBeTruthy();
    onSave.mockResolvedValueOnce("row nope");
    fireEvent.click(screen.getByRole("button", { name: "Save" }));
    expect(await screen.findByText("row nope")).toBeTruthy();
    fireEvent.click(screen.getByRole("checkbox", { name: "Select Drops" }));
    fireEvent.click(screen.getByRole("button", { name: /Assign to/ }));
    expect(await screen.findByText("1 medicine → A3-12")).toBeTruthy();
    onBulk.mockResolvedValueOnce("bulk nope");
    fireEvent.click(screen.getByRole("checkbox", { name: "Select Drops" }));
    fireEvent.click(screen.getByRole("button", { name: /Assign to/ }));
    expect(await screen.findByText("bulk nope")).toBeTruthy();

    fireEvent.click(screen.getByRole("checkbox", { name: "Show only medicines with no location" }));
    expect(screen.getByText("Crocin")).toBeTruthy();
    expect(screen.getByText("A1 · B2")).toBeTruthy();
    fireEvent.click(screen.getByRole("checkbox", { name: "Select all shown" }));
    fireEvent.click(screen.getByRole("button", { name: /Assign to/ }));
    expect(await screen.findByText("2 medicines → A3-12")).toBeTruthy();
    expect((screen.getByLabelText("Location for Crocin") as HTMLInputElement).value).toBe("A1");
    view.rerender(
      <AssignLocations
        products={[{ ...placed, rack: "C9" }]}
        query=""
        canUpdate
        fault=""
        onSave={onSave}
        onBulk={onBulk}
      />,
    );
    expect((screen.getByLabelText("Location for Crocin") as HTMLInputElement).value).toBe("C9");

    view.rerender(
      <AssignLocations
        products={[placed]}
        query="nope"
        canUpdate
        fault=""
        onSave={onSave}
        onBulk={onBulk}
      />,
    );
    expect(screen.getByText("No medicines match.")).toBeTruthy();
    fireEvent.click(screen.getByRole("checkbox", { name: "Select all shown" }));
    view.rerender(
      <AssignLocations
        products={[{ ...placed, rack: "C9" }]}
        query=""
        canUpdate={false}
        fault=""
        onSave={onSave}
        onBulk={onBulk}
      />,
    );
    expect(screen.getByText("Crocin")).toBeTruthy();
    expect(screen.queryByLabelText("Location for Crocin")).toBeNull();
    fireEvent.click(screen.getByRole("checkbox", { name: "Show only medicines with no location" }));
    expect(screen.getByText("Every medicine has a location. Nice and tidy!")).toBeTruthy();
  });
});
