import type { ExpenseDraft, ExpenseList } from "@/libs/utils/expensesUtils/model";
import { savedCategory } from "@/libs/utils/expensesUtils/model";
import { request, withQuery } from "@/services/http";

export type ExpenseQuery = {
  page: number;
  size: number;
  from: string;
  to: string;
  category?: string;
  q?: string;
};

export function listExpenses(query: ExpenseQuery) {
  return request<ExpenseList>(
    withQuery("/pharmacy/expenses", {
      page: query.page,
      size: query.size,
      from: query.from,
      to: query.to,
      category: query.category && query.category !== "all" ? query.category : undefined,
      q: query.q,
    }),
  );
}

export function exportExpenses(query: Omit<ExpenseQuery, "page" | "size">) {
  return request<string>(
    withQuery("/pharmacy/expenses/export", {
      from: query.from,
      to: query.to,
      category: query.category && query.category !== "all" ? query.category : undefined,
      q: query.q,
    }),
  );
}

export function createExpense(draft: ExpenseDraft, key: string) {
  return request<{ expense: ExpenseList["expenses"][number] }>("/pharmacy/expenses", {
    method: "POST",
    headers: { "Idempotency-Key": key },
    body: {
      spentOn: draft.spentOn,
      party: draft.party.trim(),
      category: savedCategory(draft),
      paymentMode: draft.paymentMode,
      amount: Number(draft.amount).toFixed(2),
      gst: draft.gst,
      note: draft.note.trim() || undefined,
    },
  });
}

export function voidExpense(number: string, reason: string) {
  return request<{ expense: ExpenseList["expenses"][number] }>(
    `/pharmacy/expenses/${encodeURIComponent(number)}/void`,
    { method: "POST", body: { reason } },
  );
}

export function saveOpeningCash(body: { amount: string; day: string }) {
  return request<null>("/pharmacy/opening-cash", { method: "POST", body });
}
