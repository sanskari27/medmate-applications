import { configureStore } from "@reduxjs/toolkit";
import { describe, expect, it, vi } from "vitest";
import { prescriptionsService } from "@/services/prescriptions";
import { prescriptionsReducer } from "./prescriptionsSlice";
import {
  decidePrescription,
  fetchPrescriptions,
  readPrescriptionFile,
} from "./prescriptionsThunks";
vi.mock("@/services/prescriptions", () => ({
  prescriptionsService: { list: vi.fn(), decide: vi.fn(), readFile: vi.fn() },
}));
describe("prescriptions slice", () => {
  it("stores uploads after a successful load", async () => {
    vi.mocked(prescriptionsService.list).mockResolvedValue({
      uploads: [],
      page: 1,
      size: 25,
      total: 0,
    });
    const store = configureStore({ reducer: { prescriptions: prescriptionsReducer } });
    await store.dispatch(fetchPrescriptions({ page: 1, size: 25, status: "all" }));
    expect(store.getState().prescriptions.list.status).toBe("succeeded");
  });
  it("stores the problem detail when the load fails", async () => {
    vi.mocked(prescriptionsService.list).mockRejectedValue({ detail: "Not available" });
    const store = configureStore({ reducer: { prescriptions: prescriptionsReducer } });
    await store.dispatch(fetchPrescriptions({ page: 1, size: 25, status: "all" }));
    expect(store.getState().prescriptions.list.error).toBe("Not available");
  });

  it("approves a prescription and reports both failures", async () => {
    vi.mocked(prescriptionsService.list).mockResolvedValue({
      uploads: [],
      page: 1,
      size: 25,
      total: 0,
    });
    vi.mocked(prescriptionsService.decide).mockResolvedValue({ id: "rx-1" } as never);
    const store = configureStore({ reducer: { prescriptions: prescriptionsReducer } });
    await store.dispatch(
      decidePrescription({
        id: "rx-1",
        body: { decision: "approve", expiresOn: "2026-12-31", prescribedBy: "Dr Rao", lines: [] },
      }),
    );
    await store.dispatch(fetchPrescriptions({ page: 1, size: 25, status: "pending" }));
    await store.dispatch(
      decidePrescription({
        id: "rx-1",
        body: { decision: "approve", expiresOn: "2026-12-31", prescribedBy: "Dr Rao", lines: [] },
      }),
    );
    vi.mocked(prescriptionsService.decide).mockRejectedValue(new Error("down"));
    await store.dispatch(
      decidePrescription({
        id: "rx-1",
        body: { decision: "approve", expiresOn: "2026-12-31", prescribedBy: "Dr Rao", lines: [] },
      }),
    );
    expect(store.getState().prescriptions.decide.error).toBe("Could not approve this prescription");
    await store.dispatch(
      decidePrescription({ id: "rx-1", body: { decision: "reject", reason: "no" } }),
    );
    expect(store.getState().prescriptions.decide.error).toBe("Could not reject this prescription");
  });

  it("reads the first file and a later page", async () => {
    vi.mocked(prescriptionsService.readFile).mockResolvedValue(new Blob(["rx"]));
    const store = configureStore({ reducer: { prescriptions: prescriptionsReducer } });
    await store.dispatch(readPrescriptionFile("rx-1"));
    await store.dispatch(readPrescriptionFile({ id: "rx-1", page: 1 }));
    expect(prescriptionsService.readFile).toHaveBeenCalledWith("rx-1");
    expect(prescriptionsService.readFile).toHaveBeenCalledWith("rx-1", 1);
  });
});
