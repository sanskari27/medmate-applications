import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import type { KeyboardEvent } from "react";
import { describe, expect, it, vi } from "vitest";
import type { InventoryProduct } from "@/libs/utils/inventoryUtils/model";
import type { RackGroup } from "@/screens/racks/model/model";
import { RackMap } from "./RackMap";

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
    batches: [{ batchNo: "B", expiry: "2027-01", qty: 2, rate: "1", mrp: "2" }],
    ...patch,
  };
}

const groups: RackGroup[] = [
  {
    code: "A1",
    zone: "A",
    items: [
      product({ productId: "p1", name: "Crocin", composition: "Para", rack: "A1" }),
      product({
        productId: "p0",
        name: "Gone",
        rack: "A1",
        batches: [{ batchNo: "B", expiry: "2027-01", qty: 0, rate: "1", mrp: "2" }],
      }),
    ],
  },
  { code: "B2", zone: "B", items: [] },
  {
    code: "C3",
    zone: "C",
    items: [product({ productId: "p3", name: "Solo", rack: "C3" })],
  },
];

describe("RackMap", () => {
  it("creates a rack, filters locations, and opens empty and stocked racks", async () => {
    const onCreate = vi.fn(async (code: string) => (code === "BAD" ? "nope" : null));
    const onOpen = vi.fn();
    const onProduct = vi.fn();
    const onAssign = vi.fn();
    const view = render(
      <RackMap
        groups={groups}
        query=""
        unassigned={2}
        canCreate
        onCreate={onCreate}
        onOpen={onOpen}
        onProduct={onProduct}
        onAssign={onAssign}
      />,
    );
    expect(screen.getByText("2 medicines have no rack location yet")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Assign now" }));
    expect(onAssign).toHaveBeenCalled();
    const code = screen.getByLabelText("Rack code");
    fireEvent.keyDown(code, { key: "Tab" });
    fireEvent.keyDown(code, { key: "Enter" } as unknown as KeyboardEvent);
    expect(onCreate).not.toHaveBeenCalled();
    fireEvent.change(code, { target: { value: "bad" } });
    expect((code as HTMLInputElement).value).toBe("BAD");
    fireEvent.click(screen.getByRole("button", { name: "Add rack" }));
    expect(await screen.findByText("nope")).toBeTruthy();
    fireEvent.change(code, { target: { value: "a3" } });
    fireEvent.keyDown(code, { key: "Enter" });
    expect(onCreate).toHaveBeenCalledWith("A3");
    await waitFor(() => expect((code as HTMLInputElement).value).toBe(""));

    fireEvent.click(screen.getByRole("button", { name: /Empty — click to add/ }));
    expect(screen.getByText("Crocin").className).toContain("whitespace-normal");
    fireEvent.click(screen.getByRole("button", { name: /Crocin/ }));
    fireEvent.click(screen.getByRole("button", { name: /Gone/ }));
    expect(screen.getByText("1 item · Manage")).toBeTruthy();
    expect(onOpen).toHaveBeenCalledWith("B2");
    expect(onProduct).toHaveBeenCalledWith("p1");
    expect(onProduct).toHaveBeenCalledWith("p0");
    fireEvent.click(screen.getByRole("button", { name: /A1/ }));
    expect(onOpen).toHaveBeenCalledWith("A1");

    view.rerender(
      <RackMap
        groups={groups}
        query="crocin"
        unassigned={1}
        canCreate={false}
        onCreate={onCreate}
        onOpen={onOpen}
        onProduct={onProduct}
        onAssign={onAssign}
      />,
    );
    expect(screen.queryByText(/have no rack/)).toBeNull();
    expect(screen.getByRole("button", { name: /Crocin/ })).toBeTruthy();
    expect(screen.queryByText("B2")).toBeNull();

    view.rerender(
      <RackMap
        groups={groups}
        query="b2"
        unassigned={0}
        canCreate={false}
        onCreate={onCreate}
        onOpen={onOpen}
        onProduct={onProduct}
        onAssign={onAssign}
      />,
    );
    expect(screen.getByText("B2")).toBeTruthy();
    expect(screen.getByRole("button", { name: /Empty — click to add/ })).toBeTruthy();

    view.rerender(
      <RackMap
        groups={[]}
        query="missing"
        unassigned={0}
        canCreate={false}
        onCreate={onCreate}
        onOpen={onOpen}
        onProduct={onProduct}
        onAssign={onAssign}
      />,
    );
    expect(screen.getByText("No locations match “missing”.")).toBeTruthy();
    view.rerender(
      <RackMap
        groups={[]}
        query=""
        unassigned={1}
        canCreate
        onCreate={onCreate}
        onOpen={onOpen}
        onProduct={onProduct}
        onAssign={onAssign}
      />,
    );
    expect(screen.getByText("1 medicine have no rack location yet")).toBeTruthy();
    expect(screen.getByText("No racks yet — create one above.")).toBeTruthy();
  });
});
