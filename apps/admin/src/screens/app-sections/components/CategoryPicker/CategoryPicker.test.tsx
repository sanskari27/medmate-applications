import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { CategoryPicker } from "./CategoryPicker";

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

describe("CategoryPicker", () => {
  it("searches categories and picks a match", async () => {
    const onChange = vi.fn();
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const url =
          typeof input === "string" ? input : input instanceof URL ? input.toString() : input.url;
        const q = new URL(url, "http://127.0.0.1").searchParams.get("q") ?? "";
        const categories = ["Pain", "Skin"].filter((name) =>
          name.toLowerCase().startsWith(q.toLowerCase()),
        );
        return Response.json({ categories });
      }),
    );
    render(<CategoryPicker value="" taken={["Pain"]} onChange={onChange} />);
    fireEvent.focus(screen.getByRole("combobox", { name: "Category" }));
    expect(await screen.findByRole("option", { name: "Skin" })).toBeTruthy();
    expect(screen.queryByRole("option", { name: "Pain" })).toBeNull();
    fireEvent.change(screen.getByRole("combobox", { name: "Category" }), {
      target: { value: "Sk" },
    });
    const option = await screen.findByRole("option", { name: "Skin" });
    fireEvent.mouseDown(option);
    fireEvent.click(option);
    expect(onChange).toHaveBeenCalledWith("Skin");
    fireEvent.focus(screen.getByRole("combobox", { name: "Category" }));
    expect(await screen.findByRole("listbox")).toBeTruthy();
    fireEvent.blur(screen.getByRole("combobox", { name: "Category" }));
    await waitFor(() => {
      expect(screen.queryByRole("listbox")).toBeNull();
    });
  });

  it("clears the chosen name while typing and reports no matches", async () => {
    const onChange = vi.fn();
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => Response.json({ categories: [] })),
    );
    const view = render(<CategoryPicker value="Pain" taken={[""]} onChange={onChange} />);
    fireEvent.focus(screen.getByRole("combobox", { name: "Category" }));
    expect(await screen.findByText("No categories match.")).toBeTruthy();
    fireEvent.change(screen.getByRole("combobox", { name: "Category" }), {
      target: { value: "Zz" },
    });
    expect(onChange).toHaveBeenCalledWith("");
    view.unmount();
  });

  it("ignores a search that finishes after unmount", async () => {
    let release: ((value: Response) => void) | undefined;
    vi.stubGlobal(
      "fetch",
      vi.fn(
        () =>
          new Promise<Response>((resolve) => {
            release = resolve;
          }),
      ),
    );
    const view = render(<CategoryPicker value="" taken={[]} onChange={() => {}} />);
    fireEvent.focus(screen.getByRole("combobox", { name: "Category" }));
    expect(await screen.findByRole("status")).toBeTruthy();
    view.unmount();
    release?.(Response.json({ detail: "Categories are down" }, { status: 500 }));
    await Promise.resolve();
    await Promise.resolve();
  });

  it("ignores a successful search that finishes after unmount", async () => {
    let release: ((value: Response) => void) | undefined;
    vi.stubGlobal(
      "fetch",
      vi.fn(
        () =>
          new Promise<Response>((resolve) => {
            release = resolve;
          }),
      ),
    );
    const view = render(<CategoryPicker value="" taken={[]} onChange={() => {}} />);
    fireEvent.focus(screen.getByRole("combobox", { name: "Category" }));
    expect(await screen.findByRole("status")).toBeTruthy();
    view.unmount();
    release?.(Response.json({ categories: ["Pain"] }));
    await Promise.resolve();
    await Promise.resolve();
  });

  it("shows a search problem", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => Response.json({ detail: "Categories are down" }, { status: 500 })),
    );
    render(<CategoryPicker value="" taken={[]} onChange={() => {}} />);
    fireEvent.focus(screen.getByRole("combobox", { name: "Category" }));
    expect(await screen.findByRole("alert")).toBeTruthy();
    expect(screen.getByRole("alert").textContent).toBe("Categories are down");
    await waitFor(() => {
      expect(screen.queryByRole("status")).toBeNull();
    });
  });
});
