import type { DashboardQuery, DashboardSnapshot } from "@/libs/utils/dashboardUtils/model";
import { request, withQuery } from "@/services/http";

export function readDashboard(query: DashboardQuery | string) {
  const params = typeof query === "string" ? { range: query } : query;
  return request<DashboardSnapshot>(withQuery("/pharmacy/dashboard", params));
}
