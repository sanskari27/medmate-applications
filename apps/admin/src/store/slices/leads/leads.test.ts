import { configureStore } from "@reduxjs/toolkit";
import { describe, expect, it, vi } from "vitest";
import { leadsService } from "@/services/leads";
import { leadsReducer } from "./leadsSlice";
import { fetchLeads, markLead } from "./leadsThunks";
vi.mock("@/services/leads", () => ({ leadsService: { list: vi.fn(), mark: vi.fn() } }));
describe("leads slice", () => {
  it("stores leads after a successful load", async () => {
    vi.mocked(leadsService.list).mockResolvedValue({ leads: [], page: 1, size: 25, total: 0 });
    const store = configureStore({ reducer: { leads: leadsReducer } });
    await store.dispatch(fetchLeads({ page: 1, size: 25 }));
    expect(store.getState().leads.list.status).toBe("succeeded");
  });
  it("stores the problem detail when the load fails", async () => {
    vi.mocked(leadsService.list).mockRejectedValue({ detail: "Not available" });
    const store = configureStore({ reducer: { leads: leadsReducer } });
    await store.dispatch(fetchLeads({ page: 1, size: 25 }));
    expect(store.getState().leads.list.error).toBe("Not available");
  });

  it("patches a marked lead into the loaded list", async () => {
    const kept = {
      id: "2",
      site: "nammamedmate" as const,
      type: "contact" as const,
      status: "new" as const,
      name: "Bea",
      phone: null,
      email: null,
      createdAt: "2026-01-01T00:00:00Z",
    };
    const lead = { ...kept, id: "1", status: "contacted" as const, name: "Ada" };
    vi.mocked(leadsService.list).mockResolvedValue({
      leads: [kept, { ...kept, id: "1" }],
      page: 1,
      size: 25,
      total: 2,
    });
    vi.mocked(leadsService.mark).mockResolvedValue({
      lead: { ...lead, pharmacyName: null } as never,
    });
    const store = configureStore({ reducer: { leads: leadsReducer } });
    await store.dispatch(markLead({ id: "1", status: "contacted" }));
    await store.dispatch(fetchLeads({ page: 1, size: 25 }));
    await store.dispatch(markLead({ id: "1", status: "contacted" }));
    expect(store.getState().leads.list.data?.leads.find((row) => row.id === "1")?.status).toBe(
      "contacted",
    );
    vi.mocked(leadsService.mark).mockRejectedValue(new Error("down"));
    await store.dispatch(markLead({ id: "1", status: "new" }));
    expect(store.getState().leads.mark.error).toBe("Could not update this lead");
  });
});
