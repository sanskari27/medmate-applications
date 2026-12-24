import { request } from "@/services/api";
import type {
  CasePage,
  CaseQuery,
  Faq,
  SupportCase,
  SupportMessage,
} from "@/libs/utils/support/model";

export const supportService = {
  faqs() {
    return request<Faq[]>("/api/v1/support/faqs");
  },
  cases({ status, ...page }: CaseQuery) {
    return request<CasePage | SupportCase[]>("/api/v1/support/cases", {
      params: status === "all" ? page : { ...page, status },
    });
  },
  caseDetail(id: string) {
    return request<SupportCase>(`/api/v1/support/cases/${id}`);
  },
  createFaq(body: { question: string; answer: string }) {
    return request<Faq>("/api/v1/support/faqs", { method: "POST", body });
  },
  updateFaq(id: string, body: { question: string; answer: string; published: boolean }) {
    return request<Faq>(`/api/v1/support/faqs/${id}`, { method: "PATCH", body });
  },
  reorderFaqs(ids: string[]) {
    return request<Faq[]>("/api/v1/support/faqs/order", { method: "POST", body: { ids } });
  },
  sendMessage(id: string, text: string) {
    return request<SupportMessage>(`/api/v1/support/cases/${id}/messages`, {
      method: "POST",
      body: { text },
    });
  },
  messageImage(messageId: string) {
    return request<Blob>(`/api/v1/support/messages/${messageId}/image`, { responseType: "blob" });
  },
  claim(id: string) {
    return request<SupportCase>(`/api/v1/support/cases/${id}/claim`, { method: "POST" });
  },
  resolve(id: string) {
    return request<SupportCase>(`/api/v1/support/cases/${id}/resolve`, { method: "POST" });
  },
};
