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
  it("attaches, replaces, and removes a file in every layout", async () => {
    vi.spyOn(URL, "createObjectURL").mockReturnValue("blob:preview");
    vi.spyOn(URL, "revokeObjectURL").mockImplementation(() => undefined);
    const onFile = vi.fn();
    const onRemove = vi.fn();
    const view = render(
      <DocumentField
        layout="banner"
        label="Banner"
        accept="image/*"
        stored={false}
        onFile={onFile}
      />,
    );
    fireEvent.click(screen.getByRole("button", { name: "Attach Banner" }));
    const input = view.container.querySelector("input") as HTMLInputElement;
    fireEvent.change(input, { target: { files: [] } });
    expect(onFile).not.toHaveBeenCalled();
    fireEvent.change(input, { target: { files: [text] } });
    expect(onFile).toHaveBeenCalledWith(text);

    view.rerender(
      <DocumentField
        layout="banner"
        label="Banner"
        accept="image/*"
        file={text}
        stored={false}
        onFile={onFile}
        onRemove={onRemove}
      />,
    );
    expect(screen.getByText("note.txt")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Replace Banner" }));
    fireEvent.click(screen.getByRole("button", { name: "Remove Banner" }));
    expect(onRemove).toHaveBeenCalledOnce();

    view.rerender(
      <DocumentField
        layout="banner"
        label="Banner"
        accept="image/*"
        file={pdf}
        stored={false}
        contentType="application/pdf"
        onFile={onFile}
      />,
    );
    expect(screen.getByText("gst.pdf")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Preview Banner" }));
    expect(screen.getByRole("dialog", { name: "Preview Banner" })).toBeTruthy();
    expect(screen.getByTitle("Banner")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Close" }));

    view.rerender(
      <DocumentField
        layout="banner"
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
    expect(screen.getByRole("button", { name: "Attach GST" })).toBeTruthy();
    view.rerender(
      <DocumentField
        label="GST"
        accept="image/*"
        stored
        storedUrl="/gst"
        contentType="application/pdf"
        layout="inline"
        onFile={onFile}
      />,
    );
    expect(screen.getByText("File attached")).toBeTruthy();
    vi.stubGlobal(
      "fetch",
      vi.fn(() => new Promise(() => undefined)),
    );
    fireEvent.click(screen.getByRole("button", { name: "Preview GST" }));
    expect(screen.getByText("Opening file")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Close" }));
    vi.unstubAllGlobals();
    fireEvent.click(screen.getByRole("button", { name: "Replace GST" }));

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
    fireEvent.click(screen.getByRole("button", { name: "Remove Logo" }));
    view.rerender(
      <DocumentField
        label="Logo"
        accept="image/*"
        stored
        storedUrl="https://example.com/logo.png"
        contentType="image/png"
        layout="logo"
        onFile={onFile}
      />,
    );
    expect(view.container.querySelector("img")?.getAttribute("src")).toBe(
      "https://example.com/logo.png",
    );
    fireEvent.click(screen.getByRole("button", { name: "Preview Logo" }));
    expect(screen.getByRole("img", { name: "Logo" }).getAttribute("src")).toBe(
      "https://example.com/logo.png",
    );
    fireEvent.click(screen.getByRole("dialog", { name: "Preview Logo" }).parentElement!);
    fireEvent.click(screen.getByRole("button", { name: "Preview Logo" }));
    fireEvent.click(screen.getByRole("button", { name: "Close" }));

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
    const untyped = { name: "blob" } as File;
    view.rerender(
      <DocumentField
        layout="banner"
        label="Note"
        accept="*/*"
        file={nameless}
        stored
        onFile={onFile}
      />,
    );
    view.rerender(
      <DocumentField
        layout="banner"
        label="Note"
        accept="*/*"
        file={nameless}
        stored={false}
        onFile={onFile}
      />,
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
    expect(screen.getByRole("button", { name: "Replace Note" })).toBeTruthy();

    view.rerender(
      <DocumentField label="Signature" accept="image/*" stored={false} locked layout="inline" />,
    );
    expect(screen.getByText("Not added")).toBeTruthy();
    view.rerender(
      <DocumentField label="Signature" accept="image/*" stored locked layout="inline" />,
    );
    expect(screen.queryByRole("button", { name: "Replace Signature" })).toBeNull();
    view.rerender(
      <DocumentField
        label="Note"
        accept="*/*"
        file={untyped}
        stored={false}
        layout="banner"
        onFile={onFile}
      />,
    );
    fireEvent.click(screen.getByRole("button", { name: "Preview Note" }));
    expect(screen.getByText("This file cannot be previewed.")).toBeTruthy();
    fireEvent.click(screen.getByRole("dialog", { name: "Preview Note" }).parentElement!);

    view.rerender(
      <DocumentField
        label="GST"
        accept="image/*"
        stored
        storedUrl="/missing"
        contentType="application/pdf"
        layout="inline"
        onFile={onFile}
      />,
    );
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => new Response(JSON.stringify({ detail: "Nope" }), { status: 404 })),
    );
    fireEvent.click(screen.getByRole("button", { name: "Preview GST" }));
    expect(await screen.findByText("Could not open this file")).toBeTruthy();
  });
});
