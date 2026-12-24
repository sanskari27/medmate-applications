import type {
  AuditDetail,
  AuditPage,
  AuditQuery,
  SensitiveViewPage,
  SensitiveViewQuery,
} from "@/libs/types/audit";
import { request } from "@/services/api";

/** An empty filter is left out. */
function params(query: AuditQuery | SensitiveViewQuery) {
  return Object.fromEntries(Object.entries(query).filter(([, value]) => value !== ""));
}

export const auditService = {
  list(query: AuditQuery) {
    return request<AuditPage>("/api/v1/admin/audit", { params: params(query) });
  },
  detail(id: string) {
    return request<AuditDetail>(`/api/v1/admin/audit/${id}`);
  },
  /** The accounts of a phone number. It goes in the body, so no address or server log holds it. */
  subject(phone: string) {
    return request<{ accountIds: string[] }>("/api/v1/admin/sensitive-views/subject", {
      method: "POST",
      body: { phone },
    });
  },
  views(query: SensitiveViewQuery) {
    return request<SensitiveViewPage>("/api/v1/admin/sensitive-views", { params: params(query) });
  },
};
