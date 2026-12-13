import { act, cleanup, fireEvent, render, screen } from "@testing-library/react";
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

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

describe("SectionDialog", () => {
  it("renders a new section form", async () => {
    render(
      <SectionDialog
        section={null}
        categories={[]}
        categoriesLoading={false}
        draft={blankDraft(0)}
        saving={false}
        error={null}
        onClose={() => {}}
        onSave={() => {}}
      />,
    );
    expect(await screen.findByRole("heading", { name: "Add section" })).toBeTruthy();
    expect(
      screen.getByText("Add a category on a catalog product before creating a section."),
    ).toBeTruthy();
    expect(
      (screen.getByRole("button", { name: "Save section" }) as HTMLButtonElement).disabled,
    ).toBe(true);
  });

  it("edits fields and categories, then saves or shows a problem", async () => {
    const onSave = vi.fn();
    const onClose = vi.fn();
    render(
      <SectionDialog
        section={null}
        categories={["Pain", "Skin"]}
        categoriesLoading={false}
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

    fireEvent.click(screen.getByRole("button", { name: "Add category" }));
    const selects = screen.getAllByLabelText("Category");
    fireEvent.change(selects[0], { target: { value: "Pain" } });
    fireEvent.change(selects[1], { target: { value: "Skin" } });
    fireEvent.click(screen.getAllByRole("button", { name: "Add image URL" })[0]);
    fireEvent.change(screen.getByLabelText("Image URL 1"), {
      target: { value: "http://127.0.0.1/pain.png" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Remove image" }));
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
    const onSave = vi.fn();
    render(
      <SectionDialog
        section={section}
        categories={["Pain"]}
        categoriesLoading={false}
        draft={draftFrom(section)}
        saving={false}
        error={null}
        onClose={() => {}}
        onSave={onSave}
      />,
    );
    expect(await screen.findByRole("heading", { name: "Edit section" })).toBeTruthy();
    expect(screen.queryByLabelText("Banner")).toBeNull();
    expect(screen.getAllByRole("option", { name: "Legacy" }).length).toBeGreaterThan(0);
    expect((screen.getByLabelText("Image URL 1") as HTMLInputElement).value).toBe(
      "http://127.0.0.1/pain.png",
    );
    expect((screen.getByLabelText("Image URL 2") as HTMLInputElement).value).toBe(
      "http://127.0.0.1/pain-2.png",
    );
    expect((screen.getByLabelText("Published") as HTMLInputElement).checked).toBe(true);
    fireEvent.click(screen.getByRole("button", { name: "Save section" }));
    expect(onSave).toHaveBeenCalledTimes(1);
    const saved = onSave.mock.calls[0][0] as {
      categories: { name: string; images: string[] }[];
    };
    expect(saved.categories.map((category) => category.name)).toEqual(["Pain", "Legacy"]);
    expect(saved.categories[1].images).toEqual([]);
  });

  it("shows a loading category list and disables save while a save is in flight", async () => {
    render(
      <SectionDialog
        section={null}
        categories={["Pain"]}
        categoriesLoading
        draft={blankDraft(0)}
        saving
        error={null}
        onClose={() => {}}
        onSave={() => {}}
      />,
    );
    expect(await screen.findByRole("option", { name: "Loading categories" })).toBeTruthy();
    expect(
      (screen.getByRole("button", { name: "Save section" }) as HTMLButtonElement).disabled,
    ).toBe(true);
  });

  it("does not close twice when the dialog element clears itself", async () => {
    const onClose = vi.fn();
    render(
      <SectionDialog
        section={null}
        categories={["Pain"]}
        draft={blankDraft(0)}
        saving={false}
        error={null}
        categoriesLoading={false}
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
    const onClose = vi.fn();
    render(
      <SectionDialog
        section={null}
        categories={["Pain"]}
        draft={blankDraft(0)}
        saving={false}
        error={null}
        categoriesLoading={false}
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
    const onClose = vi.fn();
    render(
      <SectionDialog
        section={null}
        categories={["Pain"]}
        draft={blankDraft(1)}
        saving={false}
        error={null}
        categoriesLoading={false}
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
        categories={["Pain"]}
        draft={blankDraft(1)}
        saving={false}
        error={null}
        categoriesLoading={false}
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
