import { request } from "@/services/api";
import type { ApprovalReceipt, CodedReason } from "@/libs/types/approvals";
import type {
  CashAccount,
  CashDeposit,
  CashoutDetail,
  CashoutPage,
  CashoutQuery,
  CashPage,
  CashQuery,
  RiderStatement,
  StatementDay,
} from "@/libs/types/riderCash";
import type { PageQuery } from "@/libs/types/paged";

const RIDERS = "/api/v1/admin/riders";
const CASHOUTS = "/api/v1/admin/rider-cashouts";

function decide<Result>(id: string, body: object) {
  return request<Result>(`${CASHOUTS}/${id}`, { method: "POST", body });
}

/** A second try with the same key records nothing twice. */
function once<Result>(path: string, key: string, body: object) {
  return request<Result>(path, { method: "POST", body, headers: { "Idempotency-Key": key } });
}

export const riderCashService = {
  held(query: CashQuery) {
    return request<CashPage>("/api/v1/admin/rider-cash", { params: query });
  },
  account(id: string, query: PageQuery) {
    return request<CashAccount>(`${RIDERS}/${id}/cash`, { params: query });
  },
  statement({ accountId, day }: StatementDay) {
    return request<RiderStatement>(`${RIDERS}/${accountId}/cash/statement`, { params: { day } });
  },
  photo(accountId: string, entryId: string) {
    return request<Blob>(`${RIDERS}/${accountId}/cash/${entryId}/photo`, { responseType: "blob" });
  },
  /** Cash held, or money for an earlier shortage. */
  handIn(accountId: string, what: "deposits" | "repayments", key: string, form: FormData) {
    return once<CashDeposit>(`${RIDERS}/${accountId}/cash-${what}`, key, form);
  },
  /** Answers a receipt when a second person must decide first. */
  correct(accountId: string, entryId: string, key: string, body: { amount: string } & CodedReason) {
    return once<ApprovalReceipt | null>(
      `${RIDERS}/${accountId}/cash/${entryId}/corrections`,
      key,
      body,
    );
  },
  shortage(accountId: string, amount: string, reason: string) {
    return request<ApprovalReceipt>(`${RIDERS}/${accountId}/cash-shortages`, {
      method: "POST",
      body: { amount, reason },
    });
  },
  cashouts(query: CashoutQuery) {
    return request<CashoutPage>(CASHOUTS, { params: query });
  },
  cashout(id: string) {
    return request<CashoutDetail>(`${CASHOUTS}/${id}`);
  },
  sent(id: string) {
    return decide(id, { decision: "sent" });
  },
  paid(id: string, body: { reference: string; paidOn: string }) {
    return decide(id, { decision: "paid", ...body });
  },
  reject(id: string, reason: CodedReason) {
    return decide(id, { decision: "rejected", ...reason });
  },
  /** Answers a request when it was marked as paid, because then a second person decides. */
  failed(id: string, reason: CodedReason) {
    return decide<{ approval: ApprovalReceipt | null }>(id, { decision: "failed", ...reason });
  },
  /** Sends one cash-out to a second person. */
  ask(id: string, reason: string) {
    return request<ApprovalReceipt>(`${CASHOUTS}/${id}/approval`, {
      method: "POST",
      body: { reason },
    });
  },
  /** The account number or UPI id of one cash-out in full. Never put it in the store. */
  async number(id: string, reason: string) {
    const { value } = await request<{ value: string }>(`${CASHOUTS}/${id}/number`, {
      method: "POST",
      body: { reason },
    });
    return value;
  },
};
