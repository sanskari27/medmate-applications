import { cleanup, renderHook, waitFor } from "@testing-library/react";
import type { ReactNode } from "react";
import { Provider } from "react-redux";
import { afterEach, describe, expect, it, vi } from "vitest";
import type { QueueKey } from "@/libs/types/queues";
import { createAppStore } from "@/store";
import { useQueueCounts } from "./useQueueCounts";

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

const all: QueueKey[] = [
  "approvals",
  "bankChanges",
  "stuckOrders",
  "applications",
  "riderApplications",
  "prescriptions",
  "orderPrescriptions",
  "medicineRequests",
  "cashouts",
  "cases",
  "leads",
];

function count(queues: QueueKey[], answer: (url: URL) => Response) {
  const urls: string[] = [];
  vi.stubGlobal(
    "fetch",
    vi.fn(async (input: RequestInfo | URL) => {
      const url = new URL((input as Request).url);
      urls.push(url.pathname + url.search);
      return answer(url);
    }),
  );
  const wrapper = ({ children }: { children: ReactNode }) => (
    <Provider store={createAppStore()}>{children}</Provider>
  );
  return { urls, ...renderHook(() => useQueueCounts(queues), { wrapper }) };
}

describe("useQueueCounts", () => {
  it("asks each queue for its open items with the shortest page", async () => {
    const { urls, result } = count(all, () => Response.json({ total: 3 }));
    await waitFor(() => expect(Object.keys(result.current)).toHaveLength(11));
    expect(result.current).toMatchObject({ stuckOrders: 3, cashouts: 3, cases: 3, leads: 3 });
    expect(urls.sort()).toEqual([
      "/api/v1/admin/approvals?page=1&size=1&state=waiting",
      "/api/v1/admin/order-prescriptions?page=1&size=1&status=pending",
      "/api/v1/admin/orders?page=1&size=1&status=STUCK",
      "/api/v1/admin/rider-cashouts?page=1&size=1&status=requested",
      "/api/v1/admin/riders?page=1&size=1&status=bank_hold",
      "/api/v1/admin/riders?page=1&size=1&status=pending",
      "/api/v1/leads?page=1&size=1&status=new",
      "/api/v1/medicine-requests?page=1&size=1&status=pending",
      "/api/v1/prescription-uploads?page=1&size=1&status=pending",
      "/api/v1/support/cases?page=1&size=1&status=waiting",
      "/pharmacy-applications?page=1&size=1",
    ]);
  });

  it("keeps the other counts when one fails", async () => {
    const { result } = count(["leads", "applications"], (url) =>
      url.pathname.includes("leads")
        ? Response.json({ detail: "Down" }, { status: 500 })
        : Response.json({ total: 5 }),
    );
    await waitFor(() => expect(result.current).toEqual({ leads: null, applications: 5 }));
  });
});
