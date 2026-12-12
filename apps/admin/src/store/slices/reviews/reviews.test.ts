import { configureStore } from "@reduxjs/toolkit";
import { describe, expect, it, vi } from "vitest";
import { reviewsService } from "@/services/reviews";
import { reviewsReducer } from "./reviewsSlice";
import { decideApplication, fetchApplications } from "./reviewsThunks";

vi.mock("@/services/reviews", () => ({
  reviewsService: { listApplications: vi.fn(), decide: vi.fn(), applicationDetail: vi.fn() },
}));

const page = { applications: [], page: 1, size: 25, total: 0 };

describe("reviews slice", () => {
  it("stores applications after a successful load", async () => {
    vi.mocked(reviewsService.listApplications).mockResolvedValue(page);
    const store = configureStore({ reducer: { reviews: reviewsReducer } });
    await store.dispatch(fetchApplications({ page: 1, size: 25 }));
    expect(store.getState().reviews.list).toMatchObject({ status: "succeeded", data: page });
  });

  it("stores the problem detail when the load fails", async () => {
    vi.mocked(reviewsService.listApplications).mockRejectedValue({ detail: "Not available" });
    const store = configureStore({ reducer: { reviews: reviewsReducer } });
    await store.dispatch(fetchApplications({ page: 1, size: 25 }));
    expect(store.getState().reviews.list).toMatchObject({
      status: "failed",
      error: "Not available",
    });
  });

  it("stores a failed decision", async () => {
    vi.mocked(reviewsService.decide).mockRejectedValue(new Error("down"));
    const store = configureStore({ reducer: { reviews: reviewsReducer } });
    await store.dispatch(
      decideApplication({ id: "app-1", route: "admin-decision", body: { decision: "approve" } }),
    );
    expect(store.getState().reviews.decide.error).toBe("Could not save this decision");
  });
});
