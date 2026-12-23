import { request } from "@/services/api";
import type {
  CashDeposit,
  CashHolding,
  Cashout,
  CashoutDecision,
  CashoutResult,
} from "@/libs/types/riderCash";

export const riderCashService = {
  held() {
    return request<{ riders: CashHolding[] }>("/api/v1/admin/rider-cash");
  },
  deposit(accountId: string, amount: string, key: string) {
    return request<CashDeposit>(`/api/v1/admin/riders/${accountId}/cash-deposits`, {
      method: "POST",
      body: { amount },
      headers: { "Idempotency-Key": key },
    });
  },
  cashouts() {
    return request<{ cashouts: Cashout[] }>("/api/v1/admin/rider-cashouts");
  },
  decide(id: string, decision: CashoutDecision) {
    return request<CashoutResult>(`/api/v1/admin/rider-cashouts/${id}`, {
      method: "POST",
      body: { decision },
    });
  },
};
