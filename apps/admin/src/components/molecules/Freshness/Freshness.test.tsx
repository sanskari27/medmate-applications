import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, expect, it, vi } from "vitest";
import { idle } from "@/libs/types/asyncState";
import { Freshness } from "./Freshness";

afterEach(cleanup);

// 04 rule 5
it("says when the data arrived, and refreshes on request", () => {
  const onRefresh = vi.fn();
  const view = render(<Freshness state={idle()} onRefresh={onRefresh} />);
  expect(screen.queryByText(/Updated/)).toBeNull();
  view.rerender(<Freshness state={{ ...idle(), loadedAt: Date.now() }} onRefresh={onRefresh} />);
  expect(screen.getByText(/^Updated \d{2}:\d{2} IST$/)).toBeTruthy();
  fireEvent.click(screen.getByRole("button", { name: "Refresh" }));
  expect(onRefresh).toHaveBeenCalledOnce();
  expect(screen.getByRole("button").getAttribute("aria-busy")).toBe("false");
  view.rerender(<Freshness state={{ ...idle(), status: "loading" }} onRefresh={onRefresh} />);
  expect(screen.getByRole("button").getAttribute("aria-busy")).toBe("true");
});
