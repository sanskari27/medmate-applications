import { cleanup, render, screen } from "@testing-library/react";
import { Provider } from "react-redux";
import { createMemoryRouter, RouterProvider } from "react-router-dom";
import { afterEach, describe, expect, it } from "vitest";
import { createAppStore } from "@/store";
import { argKey, idle, type AsyncState } from "@/libs/types/asyncState";
import { RecordPage } from "../RecordPage";
import { LoadedRecord } from "./LoadedRecord";

afterEach(cleanup);

const BACK = { to: "/orders", label: "Orders" };

function show(state: AsyncState<string>) {
  const page = (
    <LoadedRecord
      title="Order"
      back={BACK}
      state={state}
      arg="a"
      loading="Loading order"
      failed="Could not load this order"
      onRetry={() => {}}
    >
      {(name) => <RecordPage title={name} back={BACK} />}
    </LoadedRecord>
  );
  const at = { pathname: "/orders/a", state: { from: "/orders?q=ria", notice: "Approved." } };
  const router = createMemoryRouter([{ path: "*", element: page }], { initialEntries: [at] });
  render(
    <Provider store={createAppStore()}>
      <RouterProvider router={router} />
    </Provider>,
  );
  return () => router.state.location.state as { notice?: string };
}

describe("LoadedRecord", () => {
  it.each([
    ["loading", { ...idle<string>(), status: "loading" as const }, "Loading order"],
    ["failed", { ...idle<string>(), status: "failed" as const }, "Could not load this order"],
  ])("names a %s record, its browser tab and its way back", (_name, state, text) => {
    document.title = "The page before";
    const arrival = show(state);
    // The record that follows still needs the notice of the page before it.
    expect(arrival().notice).toBe("Approved.");
    expect(screen.getByRole("heading", { level: 1, name: "Order" })).toBeTruthy();
    expect(document.title).toBe("Order · MedMate admin");
    expect(screen.getByRole("link", { name: "Orders" }).getAttribute("href")).toBe("/orders?q=ria");
    expect(screen.getByText(text)).toBeTruthy();
  });

  it("shows the record when it is here", () => {
    show({ ...idle("Order A"), status: "succeeded", key: argKey("a") });
    expect(screen.getByRole("heading", { level: 1, name: "Order A" })).toBeTruthy();
    expect(screen.queryByRole("heading", { level: 1, name: "Order" })).toBeNull();
  });
});
