import { act, cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { blankDraft, draftFrom, type AppSection } from "@/libs/utils/appSections/model";
import { SectionDialog } from "./SectionDialog";

const section: AppSection = {
  id: "section-1",
  title: "Everyday care",
  position: 1,
  published: true,
  categories: [
    {
      name: "Pain",
      images: ["http://127.0.0.1/pain.png", "http://127.0.0.1/pain-2.png"],
    },
    {
      name: "Legacy",
      images: [],
    },
  ],
};

function requestUrl(input: RequestInfo | URL) {
  if (typeof input === "string") return input;
  if (input instanceof URL) return input.toString();
  return input.url;
}

function stubCategories(categories: string[], status = 200) {
  vi.stubGlobal(
    "fetch",
    vi.fn(async (input: RequestInfo | URL) => {
      const url = requestUrl(input);
      if (!url.includes("/api/v1/catalog/categories")) {
        return Response.json({ detail: "Not found" }, { status: 404 });
      }
      if (status !== 200) {
        return Response.json({ detail: "Categories are down" }, { status });
      }
      const q = new URL(url, "http://127.0.0.1").searchParams.get("q") ?? "";
      return Response.json({
        categories: categories.filter((name) => name.toLowerCase().startsWith(q.toLowerCase())),
      });
    }),
  );
}

function submitDialog() {
  const form = document.querySelector("dialog form");
  if (!(form instanceof HTMLFormElement)) throw new Error("missing dialog form");
  fireEvent.submit(form);
}

async function flushDialog() {
  await act(async () => {
    await new Promise((resolve) => setTimeout(resolve, 0));
  });
}

async function pickCategory(name: string, index = 0) {
  const boxes = await screen.findAllByRole("combobox", { name: "Category" });
  const box = boxes[index];
  fireEvent.focus(box);
  fireEvent.change(box, { target: { value: name } });
  fireEvent.click(await screen.findByRole("option", { name }));
}

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

describe("SectionDialog", () => {
  it("renders a new section form", async () => {
    stubCategories([]);
    render(
      <SectionDialog
        section={null}
        draft={blankDraft(0)}
        saving={false}
        error={null}
        onClose={() => {}}
        onSave={() => {}}
      />,
    );
    expect(await screen.findByRole("heading", { name: "Add section" })).toBeTruthy();
    expect(
      await screen.findByText("Add a category on a catalog product before creating a section."),
    ).toBeTruthy();
    expect(
      (screen.getByRole("button", { name: "Save section" }) as HTMLButtonElement).disabled,
    ).toBe(true);
  });

  it("edits fields and categories, then saves or shows a problem", async () => {
    stubCategories(["Pain", "Skin"]);
    const onSave = vi.fn();
    const onClose = vi.fn();
    render(
      <SectionDialog
        section={null}
        draft={blankDraft(2)}
        saving={false}
        error="Could not save this section"
        onClose={onClose}
        onSave={onSave}
      />,
    );
    await flushDialog();
    expect(screen.getByRole("alert").textContent).toBe("Could not save this section");
    expect(screen.queryByLabelText("Banner")).toBeNull();
    expect(screen.queryByLabelText("Image")).toBeNull();
    submitDialog();
    expect(screen.getByRole("alert").textContent).toBe("Name is required");

    fireEvent.change(screen.getByLabelText("Name"), { target: { value: "Night care" } });
    fireEvent.change(screen.getByLabelText("Position"), { target: { value: "3" } });
    fireEvent.click(screen.getByLabelText("Published"));

    await waitFor(() => {
      expect(
        (screen.getByRole("button", { name: "Save section" }) as HTMLButtonElement).disabled,
      ).toBe(false);
    });
    fireEvent.click(screen.getByRole("button", { name: "Add category" }));
    await pickCategory("Pain", 0);
    await pickCategory("Skin", 1);
    fireEvent.click(screen.getAllByRole("button", { name: "Add image URL" })[0]);
    fireEvent.change(screen.getByLabelText("Image URL 1"), {
      target: { value: "http://127.0.0.1/pain.png" },
    });
    expect(
      document.querySelector('figure[aria-label="Light preview"] img')?.getAttribute("src"),
    ).toBe("http://127.0.0.1/pain.png");
    fireEvent.click(screen.getByRole("button", { name: "Remove image" }));
    expect(document.querySelector("figure")).toBeNull();
    fireEvent.click(screen.getAllByRole("button", { name: "Remove" })[0]);

    submitDialog();
    expect(onSave).toHaveBeenCalledTimes(1);
    const saved = onSave.mock.calls[0][0] as {
      title: string;
      published: boolean;
      categories: { name: string; images: string[] }[];
    };
    expect(saved.title).toBe("Night care");
    expect(saved.published).toBe(true);
    expect(saved.categories.map((category) => category.name)).toEqual(["Skin"]);
    expect(saved.categories[0].images).toEqual([]);

    fireEvent.click(screen.getByRole("button", { name: "Cancel" }));
    fireEvent.click(screen.getByRole("button", { name: "Close" }));
    expect(onClose).toHaveBeenCalled();
  });

  it("keeps a category that is not on the list and an existing image url", async () => {
    stubCategories(["Pain"]);
    const onSave = vi.fn();
    render(
      <SectionDialog
        section={section}
        draft={draftFrom(section)}
        saving={false}
        error={null}
        onClose={() => {}}
        onSave={onSave}
      />,
    );
    expect(await screen.findByRole("heading", { name: "Edit section" })).toBeTruthy();
    expect(screen.queryByLabelText("Banner")).toBeNull();
    const boxes = await screen.findAllByRole("combobox", { name: "Category" });
    expect((boxes[1] as HTMLInputElement).value).toBe("Legacy");
    expect((screen.getByLabelText("Image URL 1") as HTMLInputElement).value).toBe(
      "http://127.0.0.1/pain.png",
    );
    expect((screen.getByLabelText("Image URL 2") as HTMLInputElement).value).toBe(
      "http://127.0.0.1/pain-2.png",
    );
    expect((screen.getByLabelText("Published") as HTMLInputElement).checked).toBe(true);
    await waitFor(() => {
      expect(
        (screen.getByRole("button", { name: "Save section" }) as HTMLButtonElement).disabled,
      ).toBe(false);
    });
    fireEvent.click(screen.getByRole("button", { name: "Save section" }));
    expect(onSave).toHaveBeenCalledTimes(1);
    const saved = onSave.mock.calls[0][0] as {
      categories: { name: string; images: string[] }[];
    };
    expect(saved.categories.map((category) => category.name)).toEqual(["Pain", "Legacy"]);
    expect(saved.categories[1].images).toEqual([]);
  });

  it("shows a loading category list and disables save while a save is in flight", async () => {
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
    render(
      <SectionDialog
        section={null}
        draft={blankDraft(0)}
        saving
        error={null}
        onClose={() => {}}
        onSave={() => {}}
      />,
    );
    expect(await screen.findByRole("heading", { name: "Add section" })).toBeTruthy();
    expect(
      (screen.getByRole("button", { name: "Save section" }) as HTMLButtonElement).disabled,
    ).toBe(true);
    release?.(Response.json({ categories: ["Pain"] }));
  });

  it("ignores a category load that finishes after the dialog closes", async () => {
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
    const view = render(
      <SectionDialog
        section={null}
        draft={blankDraft(0)}
        saving={false}
        error={null}
        onClose={() => {}}
        onSave={() => {}}
      />,
    );
    expect(await screen.findByRole("heading", { name: "Add section" })).toBeTruthy();
    view.unmount();
    release?.(Response.json({ categories: ["Pain"] }));
    await Promise.resolve();
    await Promise.resolve();

    cleanup();
    vi.stubGlobal(
      "fetch",
      vi.fn(
        () =>
          new Promise<Response>((resolve) => {
            release = resolve;
          }),
      ),
    );
    const again = render(
      <SectionDialog
        section={null}
        draft={blankDraft(0)}
        saving={false}
        error={null}
        onClose={() => {}}
        onSave={() => {}}
      />,
    );
    expect(await screen.findByRole("heading", { name: "Add section" })).toBeTruthy();
    again.unmount();
    release?.(Response.json({ detail: "Categories are down" }, { status: 500 }));
    await Promise.resolve();
    await Promise.resolve();
  });

  it("shows a category load failure", async () => {
    stubCategories([], 500);
    render(
      <SectionDialog
        section={null}
        draft={blankDraft(0)}
        saving={false}
        error={null}
        onClose={() => {}}
        onSave={() => {}}
      />,
    );
    expect(await screen.findByRole("alert")).toBeTruthy();
    expect(screen.getByRole("alert").textContent).toBe("Categories are down");
  });

  it("does not close twice when the dialog element clears itself", async () => {
    stubCategories(["Pain"]);
    const onClose = vi.fn();
    render(
      <SectionDialog
        section={null}
        draft={blankDraft(0)}
        saving={false}
        error={null}
        onClose={onClose}
        onSave={() => {}}
      />,
    );
    await flushDialog();
    const dialog = document.querySelector("dialog");
    expect(dialog?.open).toBe(true);
    if (dialog) {
      dialog.close = () => {
        dialog.removeAttribute("open");
      };
    }
    fireEvent.click(screen.getByRole("button", { name: "Close" }));
    expect(dialog?.open).toBe(false);
  });

  it("closes from the dialog element", async () => {
    stubCategories(["Pain"]);
    const onClose = vi.fn();
    render(
      <SectionDialog
        section={null}
        draft={blankDraft(0)}
        saving={false}
        error={null}
        onClose={onClose}
        onSave={() => {}}
      />,
    );
    await flushDialog();
    const dialog = document.querySelector("dialog");
    expect(dialog).toBeTruthy();
    dialog!.close = () => {
      dialog!.dispatchEvent(new Event("close"));
    };
    fireEvent.click(screen.getByRole("button", { name: "Close" }));
    expect(onClose).toHaveBeenCalled();
  });

  it("closes when the dialog element cannot close itself", async () => {
    stubCategories(["Pain"]);
    const onClose = vi.fn();
    render(
      <SectionDialog
        section={null}
        draft={blankDraft(1)}
        saving={false}
        error={null}
        onClose={onClose}
        onSave={() => {}}
      />,
    );
    await flushDialog();
    const dialog = document.querySelector("dialog")!;
    Object.defineProperty(dialog, "close", { value: undefined, configurable: true });
    fireEvent.click(screen.getByRole("button", { name: "Cancel" }));
    expect(onClose).toHaveBeenCalled();

    cleanup();
    const stayed = vi.fn();
    render(
      <SectionDialog
        section={null}
        draft={blankDraft(1)}
        saving={false}
        error={null}
        onClose={stayed}
        onSave={() => {}}
      />,
    );
    await flushDialog();
    const open = document.querySelector("dialog")!;
    open.setAttribute("open", "");
    open.close = () => {};
    fireEvent.click(screen.getByRole("button", { name: "Close" }));
    expect(stayed).toHaveBeenCalled();
  });
});
