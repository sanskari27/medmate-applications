import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { Provider } from "react-redux";
import { MemoryRouter, Route, Routes, useLocation } from "react-router-dom";
import { afterEach, describe, expect, it } from "vitest";
import { createAppStore } from "@/store";
import { signInAs } from "../../../../test-rights";
import { RecordLink } from "./RecordLink";

afterEach(cleanup);

function Target() {
  return <p>{(useLocation().state as { from: string }).from}</p>;
}

function show(role: string, right?: "riders:act") {
  signInAs(role);
  render(
    <Provider store={createAppStore()}>
      <MemoryRouter initialEntries={["/orders?q=ria"]}>
        <Routes>
          <Route
            path="/orders"
            element={
              <RecordLink to="/riders/r" right={right}>
                Asha
              </RecordLink>
            }
          />
          <Route path="/riders/r" element={<Target />} />
        </Routes>
      </MemoryRouter>
    </Provider>,
  );
}

describe("RecordLink", () => {
  // 04 rule 2 and 01 AC-3
  it("is a link for a role that can open the target, and carries the way back", () => {
    show("compliance", "riders:act");
    fireEvent.click(screen.getByRole("link", { name: "Asha" }));
    expect(screen.getByText("/orders?q=ria")).toBeTruthy();
  });

  it("is plain text for a role without the right", () => {
    show("sales", "riders:act");
    expect(screen.getByText("Asha")).toBeTruthy();
    expect(screen.queryByRole("link")).toBeNull();
  });

  it("is always a link when no right is named", () => {
    show("sales");
    expect(screen.getByRole("link", { name: "Asha" })).toBeTruthy();
  });
});
