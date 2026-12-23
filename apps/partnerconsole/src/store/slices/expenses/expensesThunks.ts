import { createAsyncThunk, type ActionReducerMapBuilder } from "@reduxjs/toolkit";
import type { ExpenseDraft, ExpenseList } from "@/libs/utils/expensesUtils/model";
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
  saveOpeningCash,
  voidExpense,
  type ExpenseQuery,
} from "@/services/expenses";
import { attempt, writeThen } from "@/store/attempt";
import type { ExpensesState } from "./expensesSlice";

export const loadExpenses = createAsyncThunk<ExpenseList, ExpenseQuery, { rejectValue: string }>(
  "expenses/load",
  (query, thunkApi) =>
    attempt(() => listExpenses(query), "Could not load expenses", thunkApi.rejectWithValue),
);

export const createExpenseRequest = createAsyncThunk<
  ExpenseList | null,
  ExpenseDraft & { key: string },
  { rejectValue: string }
>("expenses/create", async ({ key, ...draft }, thunkApi) => {
  try {
    await createExpense(draft, key);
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

export const voidExpenseRequest = createAsyncThunk<
  ExpenseList | null,
  { number: string; reason: string },
  { rejectValue: string }
>("expenses/void", (input, thunkApi) =>
  writeThen(
    () => voidExpense(input.number, input.reason),
    () =>
      listExpenses((thunkApi.getState() as unknown as { expenses: ExpensesState }).expenses.query!),
    "Could not void the expense",
    thunkApi.rejectWithValue,
  ),
);

export const saveOpeningCashRequest = createAsyncThunk<
  null,
  { amount: string; day: string },
  { rejectValue: string }
>("expenses/openingCash", (body, thunkApi) =>
  attempt(() => saveOpeningCash(body), "Could not save the opening cash", thunkApi.rejectWithValue),
);

export const exportExpensesRequest = createAsyncThunk<
  string,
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
    .addCase(voidExpenseRequest.pending, (state) => beginTask(state.save))
    .addCase(voidExpenseRequest.fulfilled, (state, action) => {
      succeedTask(state.save);
      if (action.payload) succeed(state.list, action.payload);
    })
    .addCase(voidExpenseRequest.rejected, (state, action) => {
      fail(state.save, rejectedText(action.payload, "Could not void the expense"));
    })
    .addCase(saveOpeningCashRequest.pending, (state) => beginTask(state.save))
    .addCase(saveOpeningCashRequest.fulfilled, (state) => succeedTask(state.save))
    .addCase(saveOpeningCashRequest.rejected, (state, action) => {
      fail(state.save, rejectedText(action.payload, "Could not save the opening cash"));
    })
    .addCase(exportExpensesRequest.pending, (state) => beginTask(state.exporting))
    .addCase(exportExpensesRequest.fulfilled, (state) => succeedTask(state.exporting))
    .addCase(exportExpensesRequest.rejected, (state, action) => {
      fail(state.exporting, rejectedText(action.payload, "Could not download expenses"));
    });
}
