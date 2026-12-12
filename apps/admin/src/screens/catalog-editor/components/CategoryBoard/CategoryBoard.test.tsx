import { act, cleanup, fireEvent, render, screen } from "@testing-library/react";
import { useState } from "react";
import { afterEach, describe, expect, it } from "vitest";
import { CategoryBoard } from "./CategoryBoard";

function Shelf({ initial }: { initial: string[] }) {
  const [names, setNames] = useState(initial);
  return <CategoryBoard names={names} onChange={setNames} />;
}

function namesWithHole(values: string[]): string[] {
  let inMap = false;
  return new Proxy(values, {
    get(target, prop, receiver) {
      if (prop === "map") {
        return (fn: (value: string, index: number, array: string[]) => unknown) => {
          inMap = true;
          try {
            return Array.prototype.map.call(target, fn) as string[];
          } finally {
            inMap = false;
          }
        };
      }
      if (!inMap && typeof prop === "string" && /^\d+$/.test(prop)) return undefined;
      return Reflect.get(target, prop, receiver) as unknown;
    },
  }) as string[];
}

afterEach(() => {
  cleanup();
});

describe("CategoryBoard", () => {
  it("renders a category name", () => {
    render(<CategoryBoard names={["Analgesics"]} onChange={() => {}} />);
    expect(screen.getByText("Analgesics")).toBeTruthy();
    expect(screen.getByText("1 label")).toBeTruthy();
  });

  it("adds, renames, and removes labels", () => {
    render(<Shelf initial={["Skin", "Skin", ""]} />);
    expect(screen.getByText("3 labels")).toBeTruthy();
    expect(screen.getByRole("button", { name: "Edit Skin 1" })).toBeTruthy();
    expect(screen.getByRole("button", { name: "Edit Skin 2" })).toBeTruthy();
    expect(screen.getByRole("button", { name: "Edit Empty" })).toBeTruthy();

    const add = screen.getByRole("textbox", { name: "Add category" });
    fireEvent.keyDown(add, { key: "a" });
    fireEvent.change(add, { target: { value: "   " } });
    fireEvent.keyDown(add, { key: "Enter" });
    fireEvent.keyDown(add, { key: "Enter", isComposing: true });
    fireEvent.keyDown(add, { key: "Enter", keyCode: 229 });
    fireEvent.click(screen.getByRole("button", { name: "Add category" }));
    expect(screen.queryByRole("button", { name: "Edit Bath" })).toBeNull();

    fireEvent.change(add, { target: { value: "Bath" } });
    fireEvent.click(screen.getByRole("button", { name: "Add category" }));
    expect(screen.getByRole("button", { name: "Edit Bath" })).toBeTruthy();
    expect(screen.getByText("4 labels")).toBeTruthy();

    fireEvent.click(screen.getByRole("button", { name: "Edit Bath" }));
    const editing = screen.getByRole("textbox", { name: "Edit Bath" });
    fireEvent.keyDown(editing, { key: "a" });
    fireEvent.change(editing, { target: { value: "   " } });
    fireEvent.keyDown(editing, { key: "Enter" });
    fireEvent.click(screen.getByRole("button", { name: "Save Bath" }));
    expect(screen.getByRole("textbox", { name: "Edit Bath" })).toBeTruthy();
    fireEvent.change(screen.getByRole("textbox", { name: "Edit Bath" }), {
      target: { value: "Oral" },
    });
    fireEvent.keyDown(screen.getByRole("textbox", { name: "Edit Bath" }), { key: "Escape" });
    expect(screen.getByRole("button", { name: "Edit Bath" })).toBeTruthy();

    fireEvent.click(screen.getByRole("button", { name: "Edit Bath" }));
    fireEvent.change(screen.getByRole("textbox", { name: "Edit Bath" }), {
      target: { value: "Oral" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Save Bath" }));
    expect(screen.getByRole("button", { name: "Edit Oral" })).toBeTruthy();

    fireEvent.click(screen.getByRole("button", { name: "Edit Oral" }));
    fireEvent.click(screen.getByRole("button", { name: "Remove Empty" }));
    expect(screen.getByRole("textbox", { name: "Edit Oral" })).toBeTruthy();
    fireEvent.keyDown(screen.getByRole("textbox", { name: "Edit Oral" }), { key: "Escape" });

    fireEvent.click(screen.getByRole("button", { name: "Edit Skin 1" }));
    fireEvent.click(screen.getByRole("button", { name: "Remove Oral" }));
    expect(screen.getByRole("textbox", { name: "Edit Skin 1" })).toBeTruthy();
    fireEvent.keyDown(screen.getByRole("textbox", { name: "Edit Skin 1" }), { key: "Escape" });
    const removeFirst = screen.getByRole("button", { name: "Remove Skin 1" });
    const propsKey = Object.keys(removeFirst).find((name) => name.startsWith("__reactProps"));
    const removeWhileEditing = (removeFirst as unknown as Record<string, { onClick: () => void }>)[
      propsKey ?? ""
    ].onClick;
    fireEvent.click(screen.getByRole("button", { name: "Edit Skin 1" }));
    act(() => {
      removeWhileEditing();
    });
    expect(screen.queryByRole("textbox", { name: "Edit Skin 1" })).toBeNull();
    fireEvent.click(screen.getByRole("button", { name: "Remove Skin" }));
    expect(screen.getByText("None yet")).toBeTruthy();
    expect(
      screen.getByText("Nothing on this shelf yet. Type a label and press Enter."),
    ).toBeTruthy();
  });

  it("reads a missing name while editing and while painting the chip", () => {
    render(<CategoryBoard names={namesWithHole(["Pain"])} onChange={() => {}} />);
    expect(screen.getByRole("button", { name: "Edit Pain" })).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Edit Pain" }));
    expect((screen.getByRole("textbox", { name: "Edit Pain" }) as HTMLInputElement).value).toBe("");
  });
});
