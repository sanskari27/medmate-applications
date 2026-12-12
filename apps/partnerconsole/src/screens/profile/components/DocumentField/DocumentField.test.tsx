import { fireEvent, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { DocumentField } from "./DocumentField";

const image = new File(["img"], "logo.png", { type: "image/png" });
const pdf = new File(["pdf"], "gst.pdf", { type: "application/pdf" });
const text = new File(["txt"], "note.txt", { type: "text/plain" });

afterEach(() => {
  vi.restoreAllMocks();
});

describe("DocumentField", () => {
  it("attaches, replaces, and removes a file in every layout", () => {
    vi.spyOn(URL, "createObjectURL").mockReturnValue("blob:preview");
    vi.spyOn(URL, "revokeObjectURL").mockImplementation(() => undefined);
    const onFile = vi.fn();
    const onRemove = vi.fn();
    const view = render(
      <DocumentField label="Banner" accept="image/*" stored={false} onFile={onFile} />,
    );
    fireEvent.click(screen.getByRole("button", { name: "Attach" }));
    const input = view.container.querySelector("input") as HTMLInputElement;
    fireEvent.change(input, { target: { files: [] } });
    expect(onFile).not.toHaveBeenCalled();
    fireEvent.change(input, { target: { files: [text] } });
    expect(onFile).toHaveBeenCalledWith(text);

    view.rerender(
      <DocumentField
        label="Banner"
        accept="image/*"
        file={text}
        stored={false}
        onFile={onFile}
        onRemove={onRemove}
      />,
    );
    expect(screen.getByText("note.txt")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Replace" }));
    fireEvent.click(screen.getByRole("button", { name: "Remove" }));
    expect(onRemove).toHaveBeenCalledOnce();

    view.rerender(
      <DocumentField
        label="Banner"
        accept="image/*"
        file={pdf}
        stored={false}
        contentType="application/pdf"
        onFile={onFile}
      />,
    );
    expect(screen.getByText("File attached")).toBeTruthy();

    view.rerender(
      <DocumentField
        label="Banner"
        accept="image/*"
        file={image}
        stored
        onFile={onFile}
        onRemove={onRemove}
      />,
    );
    expect(view.container.querySelector("img")?.getAttribute("src")).toBe("blob:preview");

    view.rerender(
      <DocumentField label="GST" accept="image/*" stored={false} layout="inline" onFile={onFile} />,
    );
    expect(screen.getByRole("button", { name: "Attach" })).toBeTruthy();
    view.rerender(
      <DocumentField
        label="GST"
        accept="image/*"
        stored
        contentType="application/pdf"
        layout="inline"
        onFile={onFile}
      />,
    );
    expect(screen.getByText("File attached")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Replace" }));

    view.rerender(
      <DocumentField label="Logo" accept="image/*" stored={false} layout="logo" onFile={onFile} />,
    );
    fireEvent.click(screen.getByRole("button", { name: "Upload logo" }));
    view.rerender(
      <DocumentField
        label="Logo"
        accept="image/*"
        stored
        layout="logo"
        onFile={onFile}
        onRemove={onRemove}
      />,
    );
    expect(screen.getByRole("button", { name: "Replace logo" })).toBeTruthy();
    expect(screen.getByText("Attached")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Remove" }));

    view.rerender(
      <DocumentField
        label="Logo"
        accept="image/*"
        file={image}
        stored
        layout="logo"
        onFile={onFile}
      />,
    );
    expect(view.container.querySelector("img")).toBeTruthy();

    const nameless = { type: "text/plain" } as File;
    view.rerender(
      <DocumentField label="Note" accept="*/*" file={nameless} stored={false} onFile={onFile} />,
    );
    view.rerender(
      <DocumentField
        label="Note"
        accept="*/*"
        file={nameless}
        stored={false}
        layout="inline"
        onFile={onFile}
      />,
    );
    expect(screen.getAllByText("Replace").length).toBeGreaterThan(0);
  });
});
