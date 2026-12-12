import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { DocumentPreview } from "./DocumentPreview";

describe("DocumentPreview", () => {
  it("shows a loading message before the file opens", () => {
    render(
      <DocumentPreview label="GST" contentType="image/jpeg" src={null} error={null} loading />,
    );
    expect(screen.getByText("Opening file")).toBeTruthy();
  });

  it("says when a file cannot be previewed", () => {
    render(
      <DocumentPreview
        label="Notes"
        contentType="text/plain"
        src="blob:notes"
        error={null}
        loading={false}
      />,
    );
    expect(screen.getByText("This file cannot be previewed.")).toBeTruthy();
  });
});
