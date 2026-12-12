import type { DashboardRange, DashboardSnapshot } from "@/libs/utils/dashboardUtils/model";
import { request, withQuery } from "@/services/http";

export function readDashboard(range: DashboardRange) {
  return request<DashboardSnapshot>(withQuery("/pharmacy/dashboard", { range }));
}
