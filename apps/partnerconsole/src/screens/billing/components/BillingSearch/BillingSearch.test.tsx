import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { createRef } from "react";
import { MemoryRouter } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import type { InventoryProduct } from "@/libs/utils/inventoryUtils/model";
import { BillingSearch } from ".";

const priced: InventoryProduct = {
  productId: "med-a",
  name: "Crocin Advance",
  marketer: "GSK",
  composition: "Paracetamol 500 mg, extra filler that is long",
  form: "Tablet",
  pack: "Strip",
  type: "Tablet",
  reorderLevel: 1,
  rack: null,
  rackAlt: null,
  batches: [{ batchNo: "B1", expiry: "2027-06", qty: 4, rate: "10", mrp: "30.00", gst: 12 }],
};

const bare: InventoryProduct = {
  ...priced,
  productId: "med-b",
  name: "Plain Salt",
  composition: "",
  batches: [],
};

function renderSearch(
  props: Partial<{
    query: string;
    highlight: number;
    results: InventoryProduct[];
    total: number;
  }> = {},
) {
  const onQuery = vi.fn();
  const onKeyDown = vi.fn();
  const onClear = vi.fn();
  const onPick = vi.fn();
  const scanRef = createRef<HTMLInputElement>();
  render(
    <MemoryRouter>
      <BillingSearch
        query={props.query ?? ""}
        highlight={props.highlight ?? 0}
        results={props.results ?? []}
        total={props.total ?? 0}
        scanRef={scanRef}
        onQuery={onQuery}
        onKeyDown={onKeyDown}
        onClear={onClear}
        onPick={onPick}
      />
    </MemoryRouter>,
  );
  return { onQuery, onKeyDown, onClear, onPick };
}

describe("BillingSearch", () => {
  afterEach(() => cleanup());
  it("shows hints and writes the query when nothing is matched yet", () => {
    const { onQuery, onKeyDown } = renderSearch();
    expect(screen.getByText("Tab")).toBeTruthy();
    expect(screen.getByText("Ctrl+Enter")).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Clear" })).toBeNull();
    const scan = screen.getByLabelText("Scan or search");
    fireEvent.change(scan, { target: { value: "para" } });
    fireEvent.keyDown(scan, { key: "Enter" });
    expect(onQuery).toHaveBeenCalledWith("para");
    expect(onKeyDown).toHaveBeenCalled();
  });

  it("clears a miss and lists every match when the page is complete", () => {
    const { onClear } = renderSearch({
      query: "  salt ",
      results: [],
      total: 0,
    });
    expect(screen.getByRole("status").textContent).toContain("No medicine matches “salt”");
    fireEvent.mouseDown(screen.getByRole("button", { name: "Clear" }));
    expect(onClear).toHaveBeenCalled();
    cleanup();

    const listed = renderSearch({ query: "salt", results: [bare], total: 1, highlight: 0 });
    expect(screen.getByText("↑↓ move · Enter add · Esc close")).toBeTruthy();
    expect(screen.getByText("—")).toBeTruthy();
    expect(screen.getByText(/No composition/)).toBeTruthy();
    const option = screen.getByRole("option", { name: /Plain Salt/ });
    expect(option.querySelector("span")?.className).toContain("whitespace-normal");
    fireEvent.mouseDown(option);
    expect(listed.onPick).toHaveBeenCalledWith(bare);
  });

  it("links to inventory when more matches exist than the list shows", () => {
    renderSearch({ query: "para", results: [priced, bare], total: 8, highlight: 1 });
    const link = screen.getByRole("link", { name: "See all in inventory" });
    expect(link.getAttribute("href")).toBe("/inventory?q=para");
    expect(screen.getByText("2 of 8")).toBeTruthy();
    expect(screen.getByRole("option", { name: /Plain Salt/ }).getAttribute("aria-selected")).toBe(
      "true",
    );
    expect(screen.getByText("₹30.00")).toBeTruthy();
  });
});
