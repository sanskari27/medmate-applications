import type {
  DistributorList,
  DistributorOne,
  DistributorPayload,
  PaymentList,
  PaymentPayload,
} from "@/libs/utils/distributorsUtils/model";
import { request, withQuery } from "@/services/http";

export function listDistributors() {
  return request<DistributorList>("/pharmacy/distributors");
}

export function createDistributor(body: DistributorPayload) {
  return request<DistributorOne>("/pharmacy/distributors", { method: "POST", body });
}

export function updateDistributor(code: string, body: DistributorPayload) {
  return request<DistributorOne>(`/pharmacy/distributors/${code}`, { method: "PATCH", body });
}

export function listPayments(query: {
  code: string;
  page: number;
  size: number;
  from?: string;
  to?: string;
}) {
  return request<PaymentList>(
    withQuery(`/pharmacy/distributors/${query.code}/payments`, {
      page: query.page,
      size: query.size,
      from: query.from,
      to: query.to,
    }),
  );
}

export function recordPayment(code: string, body: PaymentPayload, key: string) {
  return request<DistributorOne>(`/pharmacy/distributors/${code}/payments`, {
    method: "POST",
    body,
    headers: { "Idempotency-Key": key },
  });
}

export function reversePayment(code: string, paymentId: string, reason: string) {
  return request<DistributorOne>(
    `/pharmacy/distributors/${code}/payments/${encodeURIComponent(paymentId)}/reverse`,
    { method: "POST", body: { reason } },
  );
}
