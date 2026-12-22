import type { DashboardQuery, DashboardSnapshot } from "@/libs/utils/dashboardUtils/model";
import { request, withQuery } from "@/services/http";

export function readDashboard(query: DashboardQuery) {
  return request<DashboardSnapshot>(
    withQuery("/pharmacy/dashboard", {
      range: query.range,
      from: query.from,
      to: query.to,
    }),
  );
}
