import { request } from "@/services/api";
import type { Lead, LeadPage, LeadStatus } from "@/libs/utils/leads/model";
import type { LeadQuery } from "./leadsTypes";

export const leadsService = {
  list(query: LeadQuery) {
    const params: Record<string, string | number> = { page: query.page, size: query.size };
    if (query.status) params.status = query.status;
    if (query.site) params.site = query.site;
    if (query.type) params.type = query.type;
    return request<LeadPage>("/api/v1/leads", { params });
  },
  detail(id: string) {
    return request<{ lead: Lead }>(`/api/v1/leads/${id}`);
  },
  mark(id: string, status: LeadStatus) {
    return request<{ lead: Lead }>(`/api/v1/leads/${id}`, { method: "PATCH", body: { status } });
  },
};
