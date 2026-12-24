import { configureStore } from "@reduxjs/toolkit";
import { describe, expect, it, vi } from "vitest";
import { caseRows, caseTotal } from "@/libs/utils/support/model";
import { supportService } from "@/services/support";
import { selectCaseClaim, selectCaseResolve, selectCases } from "./supportSelectors";
import { supportReducer } from "./supportSlice";
import {
  claimCase,
  createFaq,
  fetchCases,
  fetchFaqs,
  reorderFaqs,
  resolveCase,
  sendCaseMessage,
  updateFaq,
} from "./supportThunks";
import { supportInitialState } from "./supportTypes";
vi.mock("@/services/support", () => ({
  supportService: {
    faqs: vi.fn(),
    cases: vi.fn(),
    caseDetail: vi.fn(),
    createFaq: vi.fn(),
    updateFaq: vi.fn(),
    reorderFaqs: vi.fn(),
    sendMessage: vi.fn(),
    claim: vi.fn(),
    resolve: vi.fn(),
  },
  supportSocketUrl: () => "ws://localhost/support/stream",
}));
describe("support slice", () => {
  it("stores FAQs after a successful load", async () => {
    vi.mocked(supportService.faqs).mockResolvedValue([]);
    const store = configureStore({ reducer: { support: supportReducer } });
    await store.dispatch(fetchFaqs());
    expect(store.getState().support.faqs.status).toBe("succeeded");
  });
  it("stores the problem detail when the load fails", async () => {
    vi.mocked(supportService.faqs).mockRejectedValue({ detail: "Not available" });
    const store = configureStore({ reducer: { support: supportReducer } });
    await store.dispatch(fetchFaqs());
    expect(store.getState().support.faqs.error).toBe("Not available");
  });

  it("reads ticket rows from the case page", () => {
    const ticket = {
      id: "case-1",
      ticketNumber: "T-1",
      pharmacyId: null,
      pharmacyName: "Ada Pharmacy",
      subject: "Hours",
      category: "other",
      status: "open" as const,
      assigneeId: null,
      assigneeName: null,
      createdAt: "2026-01-01T00:00:00Z",
      resolvedAt: null,
    };
    const state = {
      support: {
        ...supportInitialState,
        cases: {
          data: { cases: [ticket], page: 1, size: 25, total: 4 },
          status: "succeeded" as const,
          error: null,
        },
      },
    };
    expect(caseRows(selectCases(state).data!)).toEqual([ticket]);
    expect(caseTotal(selectCases(state).data!)).toBe(4);
    expect(selectCaseClaim(state).status).toBe("idle");
    expect(selectCaseResolve(state).status).toBe("idle");
  });

  it("saves FAQs and case actions, then reports a failure", async () => {
    const item = { id: "case-1" };
    vi.mocked(supportService.faqs).mockResolvedValue([]);
    vi.mocked(supportService.cases).mockResolvedValue([]);
    vi.mocked(supportService.caseDetail).mockResolvedValue(item as never);
    vi.mocked(supportService.createFaq).mockResolvedValue({ id: "f1" } as never);
    vi.mocked(supportService.updateFaq).mockResolvedValue({ id: "f1" } as never);
    vi.mocked(supportService.reorderFaqs).mockResolvedValue([]);
    vi.mocked(supportService.sendMessage).mockResolvedValue({ id: "m1" } as never);
    vi.mocked(supportService.claim).mockResolvedValue(item as never);
    vi.mocked(supportService.resolve).mockResolvedValue(item as never);
    const store = configureStore({ reducer: { support: supportReducer } });
    const faq = { id: "f1", question: "q", answer: "a", published: true };
    await store.dispatch(createFaq({ question: "q", answer: "a" }));
    await store.dispatch(updateFaq(faq));
    await store.dispatch(reorderFaqs(["f1"]));
    await store.dispatch(sendCaseMessage({ id: "case-1", text: "hi" }));
    await store.dispatch(claimCase("case-1"));
    await store.dispatch(resolveCase("case-1"));
    await store.dispatch(fetchCases({ page: 1, size: 25, status: "all" }));
    await store.dispatch(sendCaseMessage({ id: "case-1", text: "again" }));
    await store.dispatch(claimCase("case-1"));
    await store.dispatch(resolveCase("case-1"));
    expect(store.getState().support.claim.status).toBe("succeeded");

    vi.mocked(supportService.createFaq).mockRejectedValue(new Error("down"));
    vi.mocked(supportService.updateFaq).mockRejectedValue(new Error("down"));
    vi.mocked(supportService.reorderFaqs).mockRejectedValue(new Error("down"));
    vi.mocked(supportService.sendMessage).mockRejectedValue(new Error("down"));
    vi.mocked(supportService.claim).mockRejectedValue(new Error("down"));
    vi.mocked(supportService.resolve).mockRejectedValue(new Error("down"));
    await store.dispatch(createFaq({ question: "q", answer: "a" }));
    await store.dispatch(updateFaq(faq));
    await store.dispatch(reorderFaqs(["f1"]));
    await store.dispatch(sendCaseMessage({ id: "case-1", text: "hi" }));
    await store.dispatch(claimCase("case-1"));
    await store.dispatch(resolveCase("case-1"));
    expect(store.getState().support.createFaq.error).toBe("Could not load support");
    expect(store.getState().support.updateFaq.error).toBe("Could not load support");
    expect(store.getState().support.reorder.error).toBe("Could not load support");
    expect(store.getState().support.send.error).toBe("Could not update this case");
    expect(store.getState().support.claim.error).toBe("Could not update this case");
    expect(store.getState().support.resolve.error).toBe("Could not update this case");
  });
});
