import { createSlice } from "@reduxjs/toolkit";
import type { ExpenseList } from "@/libs/utils/expensesUtils/model";
import { idle, type AsyncState } from "@/libs/types/asyncState";
import type { ExpenseQuery } from "@/services/expenses";
import { bindExpenses } from "./expensesThunks";

export type ExpensesState = {
  list: AsyncState<ExpenseList>;
  query: ExpenseQuery | null;
  save: AsyncState<null>;
  exporting: AsyncState<null>;
};

const initialState: ExpensesState = { list: idle(), query: null, save: idle(), exporting: idle() };
const slice = createSlice({
  name: "expenses",
  initialState,
  reducers: {},
  extraReducers: (builder) => bindExpenses(builder),
});
export const expensesReducer = slice.reducer;
