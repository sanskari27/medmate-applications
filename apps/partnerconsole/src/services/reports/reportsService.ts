import {
  normalizeReport,
  type PayoutPage,
  type PayoutStatement,
  type ReportBody,
} from "@/libs/utils/reportsUtils/model";
import { request, withQuery } from "@/services/http";

export type ReportQuery = {
  id: string;
  from?: string;
  to?: string;
  channel?: string;
  tender?: string;
  productId?: string;
  party?: string;
};

export type PayoutQuery = {
  status?: string;
  from: string;
  to: string;
  page: number;
  size: number;
};

export function listPayouts(query: PayoutQuery) {
  return request<PayoutPage>(withQuery("/api/v1/pharmacy/payouts", query));
}

export type StatementQuery = { from: string; to: string };

export function readStatement(query: StatementQuery) {
  return request<PayoutStatement>(withQuery("/api/v1/pharmacy/payouts/statement", query));
}

export function exportStatement(query: StatementQuery) {
  return request<string>(withQuery("/api/v1/pharmacy/payouts/statement/export", query), {
    responseType: "text",
  });
}

export async function readReport(query: ReportQuery) {
  const body = await request<ReportBody>(
    withQuery(`/pharmacy/reports/${query.id}`, {
      from: query.from,
      to: query.to,
      channel: query.channel,
      tender: query.tender,
      productId: query.productId,
      party: query.party,
    }),
  );
  return normalizeReport(body);
}

export function exportReport(query: ReportQuery) {
  return request<string>(
    withQuery(`/pharmacy/reports/${query.id}/export`, {
      from: query.from,
      to: query.to,
      channel: query.channel,
      tender: query.tender,
      productId: query.productId,
      party: query.party,
    }),
    { responseType: "text" },
  );
}
