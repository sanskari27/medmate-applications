import { normalizeReport, type ReportBody } from "@/libs/utils/reportsUtils/model";
import { request, withQuery } from "@/services/http";

export type ReportQuery = { id: string; from?: string; to?: string };

export async function readReport(query: ReportQuery) {
  const body = await request<ReportBody>(
    withQuery(`/pharmacy/reports/${query.id}`, { from: query.from, to: query.to }),
  );
  return normalizeReport(body);
}

export function exportReport(query: ReportQuery) {
  return request<string>(
    withQuery(`/pharmacy/reports/${query.id}/export`, { from: query.from, to: query.to }),
    { responseType: "text" },
  );
}
