import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it } from "vitest";
import { TilePreview } from "./TilePreview";

afterEach(cleanup);

describe("TilePreview", () => {
  it("warns that a category without an image is hidden", () => {
    render(<TilePreview name="Pain" url={undefined} />);
    expect(screen.getByRole("status").textContent).toContain("the app hides this category");
    expect(document.querySelector("img")).toBeNull();
  });

  it("draws the tile in light and dark, and warns until a broken link changes", () => {
    const view = render(<TilePreview name="" url="http://127.0.0.1/a.png" />);
    expect(screen.getByRole("figure", { name: "Light preview" }).textContent).toBe("Category");
    expect(screen.getByRole("figure", { name: "Dark preview" })).toBeTruthy();
    expect(screen.queryByRole("status")).toBeNull();

    fireEvent.error(document.querySelector("img")!);
    expect(screen.getByRole("status").textContent).toContain("did not load");

    view.rerender(<TilePreview name="Pain" url="http://127.0.0.1/b.png" />);
    expect(screen.queryByRole("status")).toBeNull();
  });
});
