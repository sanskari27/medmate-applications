import { configureStore } from "@reduxjs/toolkit";
import { describe, expect, it, vi } from "vitest";
import { medicineRequestsService } from "@/services/medicineRequests";
import { medicineRequestsReducer } from "./medicineRequestsSlice";
import { decideMedicineRequest, fetchMedicineRequests } from "./medicineRequestsThunks";
vi.mock("@/services/medicineRequests", () => ({
  medicineRequestsService: { list: vi.fn(), decide: vi.fn() },
}));
describe("medicineRequests slice", () => {
  it("stores requests after a successful load", async () => {
    vi.mocked(medicineRequestsService.list).mockResolvedValue({ requests: [] });
    const store = configureStore({ reducer: { medicineRequests: medicineRequestsReducer } });
    await store.dispatch(fetchMedicineRequests("all"));
    expect(store.getState().medicineRequests.list.status).toBe("succeeded");
  });
  it("stores the problem detail when the load fails", async () => {
    vi.mocked(medicineRequestsService.list).mockRejectedValue({ detail: "Not available" });
    const store = configureStore({ reducer: { medicineRequests: medicineRequestsReducer } });
    await store.dispatch(fetchMedicineRequests("all"));
    expect(store.getState().medicineRequests.list.error).toBe("Not available");
  });

  it("completes a request and reports both failures", async () => {
    vi.mocked(medicineRequestsService.list).mockResolvedValue({ requests: [] });
    vi.mocked(medicineRequestsService.decide).mockResolvedValue({ id: "r1" } as never);
    const store = configureStore({ reducer: { medicineRequests: medicineRequestsReducer } });
    await store.dispatch(
      decideMedicineRequest({
        id: "r1",
        body: { decision: "complete", productId: "p1", expiresOn: "2026-12-31" },
      }),
    );
    await store.dispatch(fetchMedicineRequests("pending"));
    await store.dispatch(
      decideMedicineRequest({
        id: "r1",
        body: { decision: "complete", productId: "p1", expiresOn: "2026-12-31" },
      }),
    );
    vi.mocked(medicineRequestsService.decide).mockRejectedValue(new Error("down"));
    await store.dispatch(
      decideMedicineRequest({
        id: "r1",
        body: { decision: "complete", productId: "p1", expiresOn: "2026-12-31" },
      }),
    );
    expect(store.getState().medicineRequests.decide.error).toBe("Could not complete this request");
    await store.dispatch(
      decideMedicineRequest({ id: "r1", body: { decision: "reject", reason: "no" } }),
    );
    expect(store.getState().medicineRequests.decide.error).toBe("Could not reject this request");
  });
});
