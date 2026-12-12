import { configureStore } from "@reduxjs/toolkit";
import { describe, expect, it, vi } from "vitest";
import { ridersService } from "@/services/riders";
import { ridersReducer } from "./ridersSlice";
import { fetchRiders, readRiderFile, reviewRider } from "./ridersThunks";

vi.mock("@/services/riders", () => ({
  ridersService: {
    listRiders: vi.fn(),
    riderDetail: vi.fn(),
    reviewRider: vi.fn(),
    readFile: vi.fn(),
  },
}));

const page = { riders: [], page: 1, size: 25, total: 0 };

describe("riders slice", () => {
  it("stores riders after a successful load", async () => {
    vi.mocked(ridersService.listRiders).mockResolvedValue(page);
    const store = configureStore({ reducer: { riders: ridersReducer } });
    await store.dispatch(fetchRiders({ page: 1, size: 25 }));
    expect(store.getState().riders.list).toMatchObject({ status: "succeeded", data: page });
  });
  it("stores the problem detail when the load fails", async () => {
    vi.mocked(ridersService.listRiders).mockRejectedValue({ detail: "Not available" });
    const store = configureStore({ reducer: { riders: ridersReducer } });
    await store.dispatch(fetchRiders({ page: 1, size: 25 }));
    expect(store.getState().riders.list).toMatchObject({
      status: "failed",
      error: "Not available",
    });
  });

  it("reviews a rider with and without a loaded list", async () => {
    vi.mocked(ridersService.listRiders).mockResolvedValue(page);
    vi.mocked(ridersService.riderDetail).mockResolvedValue({ accountId: "r1" } as never);
    vi.mocked(ridersService.reviewRider).mockResolvedValue({ accountId: "r1" } as never);
    vi.mocked(ridersService.readFile).mockResolvedValue(new Blob(["a"]));
    const store = configureStore({ reducer: { riders: ridersReducer } });
    await store.dispatch(reviewRider({ accountId: "r1", body: { decision: "approve" } }));
    await store.dispatch(fetchRiders({ page: 1, size: 25 }));
    await store.dispatch(
      reviewRider({ accountId: "r1", body: { decision: "reject", comment: "no" } }),
    );
    await expect(store.dispatch(readRiderFile("/files/a")).unwrap()).resolves.toBeInstanceOf(Blob);
    vi.mocked(ridersService.reviewRider).mockRejectedValue(new Error("down"));
    await store.dispatch(reviewRider({ accountId: "r1", body: { decision: "approve" } }));
    expect(store.getState().riders.review.error).toBe("Could not save this decision");
  });
});
