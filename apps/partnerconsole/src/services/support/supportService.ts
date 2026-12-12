import type { CasePage, Faq, SupportCase, SupportMessage } from "@/libs/utils/supportUtils/model";
import { request, withQuery } from "@/services/http";

export function listFaqs() {
  return request<Faq[]>("/support/faqs");
}

export function listCases(page: number, size: number) {
  return request<CasePage>(withQuery("/support/cases", { page, size }));
}

export function readCase(id: string) {
  return request<SupportCase>(`/support/cases/${id}`);
}

export function createCase(body: {
  kind: "ticket" | "chat";
  subject: string;
  category?: string;
  details?: string;
}) {
  return request<SupportCase>("/support/cases", { method: "POST", body });
}

export function sendCaseMessage(id: string, text: string) {
  return request<SupportMessage>(`/support/cases/${id}/messages`, {
    method: "POST",
    body: { text },
  });
}

export function resolveCase(id: string) {
  return request<SupportCase>(`/support/cases/${id}/resolve`, { method: "POST" });
}
