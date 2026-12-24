import { act, render } from "@testing-library/react";
import type { ReactNode } from "react";
import { Provider } from "react-redux";
import { createMemoryRouter, RouterProvider } from "react-router-dom";
import { expect, vi } from "vitest";
import type { WhySecondPerson } from "@/libs/types/approvals";
import { createAppStore } from "@/store";
import { signInAs } from "./test-rights";

export function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json" },
  });
}

export function file(type: string) {
  return new Response(new Blob(["bytes"], { type }), { headers: { "content-type": type } });
}

/** Why a payment needs a second person: two payments that count, and then this one. */
export const totalWhy: WhySecondPerson = {
  reason: "total",
  onePerson: { amount: "4000.00", hours: 12 },
  onlyAdminWaits: 20,
  total: "3500.00",
  counted: [
    {
      state: "paid",
      amount: "3000.00",
      at: "2026-12-23T20:00:00Z",
      by: "Nia",
      approvalId: null,
    },
    { state: "waiting", amount: "500.00", at: "2026-12-23T21:00:00Z", by: null, approvalId: "r" },
  ],
};

/** The answer of the reason list, cut down to two reasons in each area. */
export const reasonCodes = [
  "order_cancel",
  "pharmacy_stop",
  "rider_stop",
  "staff_removal",
  "money_correction",
  "cashout_reject",
  "payout_hold",
].map((area) => ({
  area,
  codes: [
    {
      code: "fraud",
      label: "Suspected fraud",
      told:
        { order_cancel: "We could not accept this order.", cashout_reject: "Hand in the cash." }[
          area
        ] ?? null,
    },
    { code: "other", label: "Other", told: null },
  ],
}));

type Answer = Response | Promise<Response> | undefined;

/** Answers each request of the page. `calls` holds "METHOD /path?query" and the sent body. */
export function serve(answer: (url: URL, request: Request, body: unknown) => Answer) {
  const calls: [string, unknown?][] = [];
  vi.stubGlobal(
    "fetch",
    vi.fn(async (input: RequestInfo | URL) => {
      const request = input as Request;
      const url = new URL(request.url);
      const text = request.method === "GET" ? "" : await request.clone().text();
      const body: unknown = text ? JSON.parse(text) : undefined;
      const line = `${request.method} ${url.pathname}${url.search}`;
      calls.push(body === undefined ? [line] : [line, body]);
      return (await answer(url, request, body)) ?? json({ detail: "Not found" }, 404);
    }),
  );
  return calls;
}

/** Opens a page for a role. `address()` is the page address of now. */
export function openPage(address: string, routes: Record<string, ReactNode>, role = "admin") {
  signInAs(role);
  const router = createMemoryRouter(
    [
      ...Object.entries(routes).map(([path, element]) => ({ path, element })),
      { path: "*", element: <p>Another page</p> },
    ],
    { initialEntries: [address] },
  );
  const store = createAppStore();
  const view = render(
    <Provider store={store}>
      <RouterProvider router={router} />
    </Provider>,
  );
  return {
    ...view,
    store,
    address: () => router.state.location.pathname + router.state.location.search,
    go: (to: string) => act(() => router.navigate(to)),
  };
}

/**
 * An answer that the test sends when it wants. It is not lost when the request starts later, and
 * `started` waits for the request, for a test about an answer that comes too late.
 */
export function held() {
  let send!: (response: Response) => void;
  const answer = new Promise<Response>((resolve) => (send = resolve));
  const ask = vi.fn(() => answer);
  return { ask, send, started: () => vi.waitFor(() => expect(ask).toHaveBeenCalled()) };
}

/** The connection goes and comes back. A page then loads its record again by itself. */
export function reconnect() {
  const online = vi.spyOn(navigator, "onLine", "get");
  for (const next of [false, true]) {
    online.mockReturnValue(next);
    act(() => void window.dispatchEvent(new Event(next ? "online" : "offline")));
  }
  online.mockRestore();
}
