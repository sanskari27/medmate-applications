import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { PageBar } from "./PageBar";

afterEach(() => {
  cleanup();
});

describe("PageBar", () => {
  it("shows the current page", () => {
    render(<PageBar page={1} size={25} total={40} onPage={() => {}} />);
    expect(screen.getByText("page 1 of 2")).toBeTruthy();
  });

  it("moves to the previous page", () => {
    const onPage = vi.fn();
    render(<PageBar page={2} size={25} total={40} onPage={onPage} />);
    fireEvent.click(screen.getByRole("button", { name: "Previous" }));
    expect(onPage).toHaveBeenCalledWith(1);
  });
});
