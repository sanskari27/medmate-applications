import { createAsyncThunk } from "@reduxjs/toolkit";
import type { CashoutDecision } from "@/libs/types/riderCash";
import { problemMessage } from "@/libs/utils/problemMessage";
import { riderCashService } from "@/services/riderCash";
import { loadThunk } from "@/store/loadThunk";

export const fetchCashHeld = loadThunk(
  "riderCash/fetchHeld",
  (_unused: void) => riderCashService.held(),
  "Could not load the cash riders hold",
);

export const fetchCashouts = loadThunk(
  "riderCash/fetchCashouts",
  (_unused: void) => riderCashService.cashouts(),
  "Could not load cash-outs",
);

export const recordDeposit = createAsyncThunk(
  "riderCash/deposit",
  async (arg: { accountId: string; amount: string; key: string }, api) => {
    try {
      return await riderCashService.deposit(arg.accountId, arg.amount, arg.key);
    } catch (error) {
      // Only this form holds the key, so staff must retry here and not in a new form.
      return api.rejectWithValue(
        problemMessage(
          error,
          "We do not know if the deposit was saved. Try again in this form, and it is saved only once. If you close the form, check the cash held first.",
        ),
      );
    } finally {
      await api.dispatch(fetchCashHeld());
    }
  },
);

export const decideCashout = createAsyncThunk(
  "riderCash/decide",
  async (arg: { id: string; decision: CashoutDecision }, api) => {
    try {
      return await riderCashService.decide(arg.id, arg.decision);
    } catch (error) {
      return api.rejectWithValue(
        problemMessage(error, "Could not save this decision. Check the list before you try again."),
      );
    } finally {
      await api.dispatch(fetchCashouts());
    }
  },
);
