import { createAsyncThunk, type ActionReducerMapBuilder } from "@reduxjs/toolkit";
import type { ExpenseDraft, ExpenseExport, ExpenseList } from "@/libs/utils/expensesUtils/model";
import {
  beginList,
  beginTask,
  fail,
  rejectedText,
  succeed,
  succeedTask,
} from "@/libs/types/asyncState";
import { problemMessage } from "@/libs/utils/problemMessage";
import {
  createExpense,
  exportExpenses,
  listExpenses,
  type ExpenseQuery,
} from "@/services/expenses";
import { attempt } from "@/store/attempt";
import type { ExpensesState } from "./expensesSlice";

export const loadExpenses = createAsyncThunk<ExpenseList, ExpenseQuery, { rejectValue: string }>(
  "expenses/load",
  (query, thunkApi) =>
    attempt(() => listExpenses(query), "Could not load expenses", thunkApi.rejectWithValue),
);

export const createExpenseRequest = createAsyncThunk<
  ExpenseList | null,
  ExpenseDraft,
  { rejectValue: string }
>("expenses/create", async (draft, thunkApi) => {
  try {
    await createExpense(draft);
  } catch (error) {
    return thunkApi.rejectWithValue(
      problemMessage(error, "Could not record the expense"),
    ) as unknown as ExpenseList | null;
  }
  const query = (thunkApi.getState() as unknown as { expenses: ExpensesState }).expenses.query;
  if (!query) return null;
  try {
    return await listExpenses(query);
  } catch {
    return null;
  }
});

export const exportExpensesRequest = createAsyncThunk<
  ExpenseExport,
  Omit<ExpenseQuery, "page" | "size">,
  { rejectValue: string }
>("expenses/export", (query, thunkApi) =>
  attempt(() => exportExpenses(query), "Could not download expenses", thunkApi.rejectWithValue),
);

export function bindExpenses(builder: ActionReducerMapBuilder<ExpensesState>) {
  builder
    .addCase(loadExpenses.pending, (state, action) => {
      state.query = action.meta.arg;
      beginList(state.list);
    })
    .addCase(loadExpenses.fulfilled, (state, action) => succeed(state.list, action.payload))
    .addCase(loadExpenses.rejected, (state, action) => {
      fail(state.list, rejectedText(action.payload, "Could not load expenses"));
    })
    .addCase(createExpenseRequest.pending, (state) => beginTask(state.save))
    .addCase(createExpenseRequest.fulfilled, (state, action) => {
      succeedTask(state.save);
      if (action.payload) succeed(state.list, action.payload);
    })
    .addCase(createExpenseRequest.rejected, (state, action) => {
      fail(state.save, rejectedText(action.payload, "Could not record the expense"));
    })
    .addCase(exportExpensesRequest.pending, (state) => beginTask(state.exporting))
    .addCase(exportExpensesRequest.fulfilled, (state) => succeedTask(state.exporting))
    .addCase(exportExpensesRequest.rejected, (state, action) => {
      fail(state.exporting, rejectedText(action.payload, "Could not download expenses"));
    });
}
