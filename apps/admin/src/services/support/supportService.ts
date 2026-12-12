import { request } from "@/services/api";
import type { CasePage, Faq, SupportCase, SupportMessage } from "@/libs/utils/support/model";

export const supportService = {
  faqs() {
    return request<Faq[]>("/support/faqs");
  },
  cases(query: { page: number; size: number }) {
    return request<CasePage | SupportCase[]>("/support/cases", { params: query });
  },
  caseDetail(id: string) {
    return request<SupportCase>(`/support/cases/${id}`);
  },
  createFaq(body: { question: string; answer: string }) {
    return request<Faq>("/support/faqs", { method: "POST", body });
  },
  updateFaq(id: string, body: { question: string; answer: string; published: boolean }) {
    return request<Faq>(`/support/faqs/${id}`, { method: "PATCH", body });
  },
  reorderFaqs(ids: string[]) {
    return request<Faq[]>("/support/faqs/order", { method: "POST", body: { ids } });
  },
  sendMessage(id: string, text: string) {
    return request<SupportMessage>(`/support/cases/${id}/messages`, {
      method: "POST",
      body: { text },
    });
  },
  claim(id: string) {
    return request<SupportCase>(`/support/cases/${id}/claim`, { method: "POST" });
  },
  resolve(id: string) {
    return request<SupportCase>(`/support/cases/${id}/resolve`, { method: "POST" });
  },
};
