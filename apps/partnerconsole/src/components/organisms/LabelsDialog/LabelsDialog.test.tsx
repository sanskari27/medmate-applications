import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { LabelsDialog } from ".";

const crocin = { productId: "DR100", name: "Crocin", copies: 2 };
const dolo = { productId: "DR200", name: "Dolo", copies: 1 };

function printed() {
  return [...document.querySelectorAll("body > .product-label-print svg")].map((barcode) =>
    barcode.getAttribute("aria-label"),
  );
}

function setCopies(name: string, value: string) {
  fireEvent.change(screen.getByLabelText(`Copies of ${name}`), { target: { value } });
}

describe("LabelsDialog", () => {
  afterEach(() => {
    cleanup();
    vi.unstubAllGlobals();
  });

  it("prints one label for each copy, grouped by product", () => {
    const print = vi.fn();
    vi.stubGlobal("print", print);
    render(<LabelsDialog items={[crocin, dolo]} onClose={vi.fn()} />);
    expect(printed()).toEqual(["Barcode DR100", "Barcode DR100", "Barcode DR200"]);
    setCopies("Dolo", "2x");
    fireEvent.click(screen.getByRole("button", { name: "Print 4 labels" }));
    expect(print).toHaveBeenCalledTimes(1);
    expect(printed()).toHaveLength(4);
  });

  it("skips a code a barcode cannot hold and says so", () => {
    render(
      <LabelsDialog
        items={[
          { productId: "DRS-0918-17-XL", name: "Long", copies: 5 },
          { productId: "", name: "Uncoded", copies: 5 },
          dolo,
        ]}
        onClose={vi.fn()}
      />,
    );
    expect(screen.getAllByText("Code cannot be printed")).toHaveLength(2);
    expect(screen.getByText("No code")).toBeTruthy();
    expect(printed()).toEqual(["Barcode DR200"]);
  });

  it("does not print an empty job or more than 500 labels", () => {
    render(<LabelsDialog items={[crocin]} onClose={vi.fn()} />);
    const button = () => screen.getByRole("button", { name: /^Print/ }) as HTMLButtonElement;
    setCopies("Crocin", "500");
    expect(button().disabled).toBe(false);
    setCopies("Crocin", "501");
    expect(button().disabled).toBe(true);
    expect(screen.getByRole("alert").textContent).toMatch(/501 labels is too many/);
    expect(printed()).toEqual([]);
    setCopies("Crocin", "");
    expect(button().disabled).toBe(true);
    expect(screen.queryByRole("alert")).toBeNull();
  });

  it("removes a product and closes", () => {
    const onClose = vi.fn();
    render(<LabelsDialog items={[crocin]} onClose={onClose} />);
    fireEvent.click(screen.getByRole("button", { name: "Remove Crocin" }));
    expect(screen.getByText("No products left to print.")).toBeTruthy();
    expect(printed()).toEqual([]);
    fireEvent.click(screen.getByRole("button", { name: "Close" }));
    expect(onClose).toHaveBeenCalled();
  });
});
