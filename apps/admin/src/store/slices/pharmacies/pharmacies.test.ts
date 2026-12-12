import { configureStore } from "@reduxjs/toolkit";
import { describe, expect, it, vi } from "vitest";
import { pharmaciesService } from "@/services/pharmacies";
import { selectFleetStats } from "./pharmaciesSelectors";
import { pharmaciesReducer } from "./pharmaciesSlice";
import {
  blockOwner,
  decideBlock,
  fetchFleet,
  fetchOwner,
  fetchOwners,
  requestBlock,
  unblockOwner,
} from "./pharmaciesThunks";

vi.mock("@/services/pharmacies", () => ({
  pharmaciesService: {
    listOwners: vi.fn(),
    fleet: vi.fn(),
  },
}));

const page = { owners: [], page: 1, size: 25, total: 0 };

describe("pharmacies slice", () => {
  it("stores owners after a successful load", async () => {
    vi.mocked(pharmaciesService.listOwners).mockResolvedValue(page);
    const store = configureStore({ reducer: { pharmacies: pharmaciesReducer } });
    await store.dispatch(fetchOwners({ page: 1, size: 25 }));
    expect(store.getState().pharmacies.list).toMatchObject({ status: "succeeded", data: page });
  });

  it("stores the problem detail when the load fails", async () => {
    vi.mocked(pharmaciesService.listOwners).mockRejectedValue({
      detail: "Pharmacy owners are not available",
    });
    const store = configureStore({ reducer: { pharmacies: pharmaciesReducer } });
    await store.dispatch(fetchOwners({ page: 1, size: 25 }));
    expect(store.getState().pharmacies.list).toMatchObject({
      status: "failed",
      error: "Pharmacy owners are not available",
    });
  });

  it("stores the fleet the dashboard reads", async () => {
    const fleet = {
      total: 1,
      status: {
        approved: 1,
        blocked: 0,
        complianceReview: 0,
        finalReview: 0,
        incomplete: 0,
        rejected: 0,
      },
      byStatus: [],
      byType: [],
      byCity: [],
      byState: [],
      byIndustry: [],
      byRegistration: [],
      byBusinessType: [],
      features: {
        pharmacies: 1,
        onlineOrders: 0,
        kiosk: 0,
        eInvoicing: 0,
        looseSelling: 0,
        lowStockAlerts: 0,
      },
      timing: { daysToSubmit: null, daysToDecision: null },
      dormant: { total: 0, pharmacies: [] },
      support: { open: 0, medianResolveHours: null },
      rankingRange: "30d",
      rankings: { sales: [], credit: [], returns: [], expiring: [], tickets: [] },
    };
    vi.mocked(pharmaciesService.fleet).mockResolvedValue(fleet);
    const store = configureStore({ reducer: { pharmacies: pharmaciesReducer } });
    await store.dispatch(fetchFleet());
    expect(store.getState().pharmacies.fleet.data?.total).toBe(1);
    expect(selectFleetStats(store.getState())).toMatchObject({
      total: "1",
      daysToSubmit: "—",
      onlineOrders: "0 of 1",
    });
    vi.mocked(pharmaciesService.fleet).mockResolvedValue({
      ...fleet,
      timing: { daysToSubmit: "3", daysToDecision: "4" },
      support: { open: 1, medianResolveHours: "5" },
    });
    await store.dispatch(fetchFleet());
    expect(selectFleetStats(store.getState())).toMatchObject({
      daysToSubmit: "3 days",
      daysToDecision: "4 days",
      medianResolve: "5 hours",
    });
  });

  it("stores a failure for owner actions", async () => {
    const store = configureStore({ reducer: { pharmacies: pharmaciesReducer } });
    await store.dispatch(fetchOwner("id"));
    expect(store.getState().pharmacies.detail.error).toBe("Could not open this pharmacy");
    await store.dispatch(requestBlock({ id: "id", reason: "closed" }));
    await store.dispatch(decideBlock({ id: "id", requestId: "req", decision: "approve" }));
    await store.dispatch(blockOwner("id"));
    await store.dispatch(unblockOwner("id"));
    expect(store.getState().pharmacies.block.error).toBe("Could not update this block");
  });
});
