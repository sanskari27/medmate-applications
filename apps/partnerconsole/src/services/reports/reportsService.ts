import type { ReportBody } from "@/libs/utils/reportsUtils/model";
import { request, withQuery } from "@/services/http";

export type ReportQuery = { id: string; from?: string; to?: string };

export function readReport(query: ReportQuery) {
  return request<ReportBody>(
    withQuery(`/pharmacy/reports/${query.id}`, { from: query.from, to: query.to }),
  );
}

export function exportReport(query: ReportQuery) {
  return request<string>(
    withQuery(`/pharmacy/reports/${query.id}/export`, { from: query.from, to: query.to }),
    { responseType: "text" },
  );
}
