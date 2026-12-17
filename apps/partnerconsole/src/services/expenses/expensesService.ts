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

export function createExpense(draft: ExpenseDraft) {
  return request<{ expense: ExpenseList["expenses"][number] }>("/pharmacy/expenses", {
    method: "POST",
    headers: { "Idempotency-Key": crypto.randomUUID() },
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
