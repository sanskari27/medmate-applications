import { render, screen } from "@testing-library/react";
import { Provider } from "react-redux";
import { describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/store";
import { AccountRestricted } from "./AccountRestricted";

describe("AccountRestricted", () => {
  it("renders", () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(
        async () =>
          new Response(JSON.stringify({ orders: [] }), {
            status: 200,
            headers: { "content-type": "application/json" },
          }),
      ),
    );
    render(
      <Provider store={createAppStore()}>
        <AccountRestricted />
      </Provider>,
    );
    expect(screen.getByText("Your account is restricted.")).toBeTruthy();
  });
});
