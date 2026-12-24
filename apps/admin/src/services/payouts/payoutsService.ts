import { request } from "@/services/api";
import type { ApprovalReceipt, CodedReason } from "@/libs/types/approvals";
import type {
  DuePage,
  DueQuery,
  OrderFilters,
  OrderPage,
  OrderPayout,
  PaymentDetail,
  PaymentFilters,
  PaymentPage,
  Prepared,
  ShopDetail,
  Statement,
  StatementQuery,
} from "@/libs/types/payouts";
import type { PageQuery } from "@/libs/types/paged";

const PAYOUTS = "/api/v1/admin/payouts";

function csv(path: string, params: object) {
  return request<string>(`${PAYOUTS}${path}`, {
    params: params as Record<string, string>,
    responseType: "text",
  });
}

function post<Result>(path: string, body?: object) {
  return request<Result>(`${PAYOUTS}${path}`, { method: "POST", body });
}

export const payoutsService = {
  due(query: DueQuery) {
    return request<DuePage>(PAYOUTS, { params: query });
  },
  orders(query: OrderFilters & PageQuery) {
    return request<OrderPage>(`${PAYOUTS}/orders`, { params: query });
  },
  ordersCsv(filters: Partial<OrderFilters>) {
    return csv("/export", filters);
  },
  payments(query: PaymentFilters & PageQuery) {
    return request<PaymentPage>(`${PAYOUTS}/payments`, { params: query });
  },
  paymentsCsv(filters: PaymentFilters) {
    return csv("/payments/export", filters);
  },
  payment(id: string) {
    return request<PaymentDetail>(`${PAYOUTS}/payments/${id}`);
  },
  shop(id: string) {
    return request<ShopDetail>(`${PAYOUTS}/shops/${id}`);
  },
  order(pharmacyId: string, id: string) {
    return request<OrderPayout>(`${PAYOUTS}/shops/${pharmacyId}/orders/${id}`);
  },
  statement({ pharmacyId, ...days }: StatementQuery) {
    return request<Statement>(`${PAYOUTS}/shops/${pharmacyId}/statement`, { params: days });
  },
  statementCsv({ pharmacyId, ...days }: StatementQuery) {
    return csv(`/shops/${pharmacyId}/statement/export`, days);
  },
  /** With the amount that the person saw for each pharmacy. The server refuses another one. */
  prepare(amounts: Record<string, string>) {
    return post<Prepared[]>("/payments", { pharmacyIds: Object.keys(amounts), amounts });
  },
  askAgain(id: string, reason: string) {
    return post<ApprovalReceipt>(`/payments/${id}/approval`, { reason });
  },
  withdraw(id: string, reason: string) {
    return post<null>(`/payments/${id}/withdraw`, { reason });
  },
  sent(id: string) {
    return post<null>(`/payments/${id}/sent`);
  },
  paid(id: string, body: { amount: string; reference: string; paidOn: string }) {
    return post<null>(`/payments/${id}/paid`, body);
  },
  /** Without a receipt when no second person was needed. */
  failed(id: string, reason: CodedReason) {
    return post<ApprovalReceipt | null>(`/payments/${id}/failed`, reason);
  },
  /** One order, or the whole pharmacy without one. */
  hold(pharmacyId: string, payoutId: string | null, reason: CodedReason) {
    return post<null>(`/shops/${pharmacyId}/holds`, { payoutId, ...reason });
  },
  release(id: string, reason: string) {
    return post<ApprovalReceipt | null>(`/holds/${id}/release`, { reason });
  },
  correct(
    pharmacyId: string,
    body: { payoutId: string; correctsId: string | null; amount: string } & CodedReason,
  ) {
    return post<ApprovalReceipt>(`/shops/${pharmacyId}/corrections`, body);
  },
  recordBank(pharmacyId: string, body: FormData) {
    return post<null>(`/shops/${pharmacyId}/bank`, body);
  },
  confirmBank(pharmacyId: string, id: string, reason: string) {
    return post<ApprovalReceipt>(`/shops/${pharmacyId}/bank/${id}/confirm`, { reason });
  },
  refuseBank(pharmacyId: string, id: string, reason: string) {
    return post<null>(`/shops/${pharmacyId}/bank/${id}/refuse`, { reason });
  },
  /** One account number or UPI id in full. Never put it in the store. */
  async number(pharmacyId: string, id: string, reason: string) {
    const { value } = await post<{ value: string }>(`/shops/${pharmacyId}/bank/${id}/number`, {
      reason,
    });
    return value;
  },
  proof(pharmacyId: string, id: string) {
    return request<Blob>(`${PAYOUTS}/shops/${pharmacyId}/bank/${id}/proof`, {
      responseType: "blob",
    });
  },
};
