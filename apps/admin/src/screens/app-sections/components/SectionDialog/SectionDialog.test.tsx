import { act, cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { blankDraft, draftFrom, type AppSection } from "@/libs/utils/appSections/model";
import { SectionDialog } from "./SectionDialog";

const section: AppSection = {
  id: "section-1",
  title: "Everyday care",
  position: 1,
  image: { contentType: "image/png", url: "http://127.0.0.1/section.png" },
  banner: { contentType: "image/webp", url: "http://127.0.0.1/banner.png" },
  categories: [
    {
      id: "category-1",
      category: "Pain",
      position: 0,
      images: [
        { id: "image-1", contentType: "image/jpeg", url: "http://127.0.0.1/pain.png" },
        { id: "image-2", contentType: "image/jpeg", url: "http://127.0.0.1/pain-2.png" },
      ],
    },
    {
      id: "category-2",
      category: "Legacy",
      position: 1,
      images: [],
    },
  ],
};

const png = (name: string) => new File(["img"], name, { type: "image/png" });

function chooseFiles(input: HTMLElement, files: File[] | null) {
  const value =
    files === null
      ? null
      : Object.assign([...files], { item: (index: number) => files[index] ?? null });
  Object.defineProperty(input, "files", { configurable: true, value });
  fireEvent.change(input);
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

  it("edits fields, artwork, and categories, then saves or shows a problem", async () => {
    URL.createObjectURL = vi.fn(() => "blob:preview");
    URL.revokeObjectURL = vi.fn();
    const onSave = vi.fn();
    const onClose = vi.fn();
    const view = render(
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
    submitDialog();
    expect(screen.getByRole("alert").textContent).toBe("Name is required");

    fireEvent.change(screen.getByLabelText("Name"), { target: { value: "Night care" } });
    fireEvent.change(screen.getByLabelText("Position"), { target: { value: "3" } });
    chooseFiles(screen.getByLabelText("Banner"), [png("banner.png")]);
    chooseFiles(screen.getByLabelText("Banner"), []);
    chooseFiles(screen.getByLabelText("Banner"), null);
    chooseFiles(screen.getByLabelText("Banner"), [png("banner.png")]);
    chooseFiles(screen.getByLabelText("Image"), [png("icon.png")]);
    expect((await screen.findAllByText("Replace")).length).toBeGreaterThan(0);

    fireEvent.click(screen.getByRole("button", { name: "Add category" }));
    const selects = screen.getAllByLabelText("Category");
    fireEvent.change(selects[0], { target: { value: "Pain" } });
    fireEvent.change(selects[1], { target: { value: "Skin" } });
    const imageInputs = screen.getAllByLabelText("Images");
    chooseFiles(imageInputs[0], null);
    chooseFiles(imageInputs[0], []);
    chooseFiles(imageInputs[0], [png("pain.png"), png("pain-2.png")]);
    chooseFiles(imageInputs[1], [png("skin.png")]);
    fireEvent.click(screen.getAllByRole("button", { name: "Remove image" })[0]);
    fireEvent.click(screen.getAllByRole("button", { name: "Remove" })[0]);

    submitDialog();
    expect(onSave).toHaveBeenCalledTimes(1);
    const saved = onSave.mock.calls[0][0] as { title: string; categories: { category: string }[] };
    expect(saved.title).toBe("Night care");
    expect(saved.categories.map((category) => category.category)).toEqual(["Skin"]);

    fireEvent.click(screen.getByRole("button", { name: "Cancel" }));
    fireEvent.click(screen.getByRole("button", { name: "Close" }));
    expect(onClose).toHaveBeenCalled();
    view.unmount();
    expect(URL.revokeObjectURL).toHaveBeenCalled();
  });

  it("keeps a category that is not on the list and previews an existing image", async () => {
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
    expect(screen.getByText("Leave empty to keep the current banner")).toBeTruthy();
    expect(screen.getAllByRole("option", { name: "Legacy" }).length).toBeGreaterThan(0);
    fireEvent.click(screen.getByRole("button", { name: "Save section" }));
    expect(screen.getByRole("alert").textContent).toBe("Each category needs an image");
    fireEvent.click(screen.getAllByRole("button", { name: "Remove" })[1]);
    fireEvent.click(screen.getByRole("button", { name: "Save section" }));
    expect(onSave).toHaveBeenCalledTimes(1);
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
