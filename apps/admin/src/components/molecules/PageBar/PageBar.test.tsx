import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { PageBar } from "./PageBar";

afterEach(cleanup);

describe("PageBar", () => {
  it("shows the rows, the true total and the page", () => {
    render(<PageBar page={2} size={25} total={40} onPage={() => {}} />);
    expect(screen.getByText("26–40 of 40")).toBeTruthy();
    expect(screen.getByText("Page 2 of 2")).toBeTruthy();
  });

  it("moves between pages", () => {
    const onPage = vi.fn();
    render(<PageBar page={2} size={25} total={75} onPage={onPage} />);
    fireEvent.click(screen.getByRole("button", { name: "Previous" }));
    fireEvent.click(screen.getByRole("button", { name: "Next" }));
    expect(onPage.mock.calls).toEqual([[1], [3]]);
  });

  it("is not there when one page holds all rows", () => {
    expect(
      render(<PageBar page={1} size={0} total={0} onPage={() => {}} />).container.innerHTML,
    ).toBe("");
  });

  it("is not there past the last page, where the list says so itself", () => {
    expect(
      render(<PageBar page={10} size={25} total={60} onPage={() => {}} />).container.innerHTML,
    ).toBe("");
  });
});
