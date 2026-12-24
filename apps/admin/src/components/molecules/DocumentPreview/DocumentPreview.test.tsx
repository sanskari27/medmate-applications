import { cleanup, render, screen } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { DocumentPages, DocumentPreview } from "./DocumentPreview";

const file = (type: string) => async () => new Blob(["x"], { type });

beforeEach(() => {
  vi.stubGlobal("URL", { ...URL, createObjectURL: () => "blob:x", revokeObjectURL: () => {} });
});
afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

describe("DocumentPreview", () => {
  it("opens an image or a PDF, and says when it cannot", async () => {
    render(<DocumentPreview fileKey="a" label="PAN card" load={file("image/png")} />);
    expect(screen.getByText("Opening file")).toBeTruthy();
    expect(await screen.findByRole("img", { name: "PAN card" })).toBeTruthy();
    render(
      <DocumentPreview fileKey="b" label="GST" contentType="application/pdf" load={file("x/y")} />,
    );
    expect(await screen.findByTitle("GST")).toBeTruthy();
    render(<DocumentPreview fileKey="c" label="Notes" load={file("text/plain")} />);
    expect(await screen.findByText("This file cannot be previewed.")).toBeTruthy();
    render(
      <DocumentPreview
        fileKey="d"
        label="Logo"
        failed="Could not open the logo"
        load={() => Promise.reject(new Error("x"))}
      />,
    );
    expect(await screen.findByText("Could not open the logo")).toBeTruthy();
  });

  it("shows every page of a prescription", async () => {
    const load = vi.fn(file("image/png"));
    render(
      <DocumentPages fileKey="o" name="rx.png" count={2} contentType="image/png" load={load} />,
    );
    expect(await screen.findByRole("img", { name: "rx.png, page 2" })).toBeTruthy();
    expect(screen.getByText("Page 1 of 2")).toBeTruthy();
    expect(load.mock.calls).toEqual([[0], [1]]);
    cleanup();
    render(
      <DocumentPages
        fileKey="o"
        name="rx.png"
        count={undefined}
        contentType="image/png"
        load={load}
      />,
    );
    expect(await screen.findByRole("img", { name: "rx.png" })).toBeTruthy();
    expect(screen.queryByText(/^Page/)).toBeNull();
  });
});
