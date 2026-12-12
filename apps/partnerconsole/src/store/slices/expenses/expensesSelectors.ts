import type { ExpensesState } from "./expensesSlice";
export const selectExpenses = (state: { expenses: ExpensesState }) => state.expenses.list;
export const selectExpenseSave = (state: { expenses: ExpensesState }) => state.expenses.save;
export const selectExpenseExport = (state: { expenses: ExpensesState }) => state.expenses.exporting;
