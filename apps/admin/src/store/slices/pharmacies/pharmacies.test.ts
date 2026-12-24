import { configureStore } from "@reduxjs/toolkit";
import { describe, expect, it, vi } from "vitest";
import { pharmaciesService } from "@/services/pharmacies";
import { selectFleetStats } from "./pharmaciesSelectors";
import { pharmaciesReducer } from "./pharmaciesSlice";
import {
  blockOwner,
  decideBlock,
  fetchFleet,
  fetchInsights,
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
      outlets: [],
      flagsEnabled: { eInvoicing: 0, looseSelling: 0, note: "note" },
      board: {
        total: 1,
        approved: 1,
        pendingCompliance: 0,
        pendingAdmin: 0,
        rejected: 0,
        other: 0,
        onlineOrders: 0,
        kiosk: 0,
        eInvoicing: 0,
        looseSelling: 0,
        lowStockAlerts: 0,
        openSupport: 0,
        dormant: 0,
        daysToSubmit: null as string | null,
        byStatus: [],
        byType: [],
        byCity: [],
        byRegistration: [],
        payable: [],
        tickets: [],
        quiet: [],
      },
    };
    vi.mocked(pharmaciesService.fleet).mockResolvedValue(fleet);
    const store = configureStore({ reducer: { pharmacies: pharmaciesReducer } });
    expect(selectFleetStats(store.getState())).toBeNull();
    await store.dispatch(fetchFleet());
    expect(store.getState().pharmacies.fleet.data?.board.total).toBe(1);
    expect(selectFleetStats(store.getState())).toMatchObject({
      total: "1",
      daysToSubmit: "—",
      onlineOrders: "0 of 1",
    });
    vi.mocked(pharmaciesService.fleet).mockResolvedValue({
      ...fleet,
      board: { ...fleet.board, daysToSubmit: "3", openSupport: 1 },
    });
    await store.dispatch(fetchFleet());
    expect(selectFleetStats(store.getState())).toMatchObject({
      daysToSubmit: "3 days",
      openSupport: "1",
    });
  });

  it("stores a failure for owner actions", async () => {
    const store = configureStore({ reducer: { pharmacies: pharmaciesReducer } });
    await store.dispatch(fetchInsights({ id: "id", range: "30d" }));
    expect(store.getState().pharmacies.insights.error).toBe("Could not load pharmacy activity");
    await store.dispatch(fetchOwner("id"));
    expect(store.getState().pharmacies.detail.error).toBe("Could not open this pharmacy");
    await store.dispatch(requestBlock({ id: "id", reason: { reasonCode: "fraud", note: "" } }));
    await store.dispatch(decideBlock({ id: "id", requestId: "req", decision: "approve" }));
    await store.dispatch(blockOwner({ id: "id", reason: { reasonCode: "fraud", note: "" } }));
    await store.dispatch(unblockOwner({ id: "id", reason: "open" }));
    expect(store.getState().pharmacies.block.error).toBe("Could not update this block");
  });
});
