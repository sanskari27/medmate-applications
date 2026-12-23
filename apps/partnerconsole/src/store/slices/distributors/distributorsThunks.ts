import {
  createAsyncThunk,
  type ActionReducerMapBuilder,
  type ThunkDispatch,
  type UnknownAction,
} from "@reduxjs/toolkit";
import type {
  DistributorList,
  DistributorOne,
  DistributorPayload,
  PaymentList,
  PaymentPayload,
} from "@/libs/utils/distributorsUtils/model";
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
  createDistributor,
  listDistributors,
  listPayments,
  recordPayment,
  reversePayment,
  updateDistributor,
} from "@/services/distributors";
import { attempt, writeThen } from "@/store/attempt";
import type { DistributorsState, PaymentQuery } from "./distributorsSlice";

export const loadDistributors = createAsyncThunk<DistributorList, void, { rejectValue: string }>(
  "distributors/load",
  (_arg, thunkApi) =>
    attempt(() => listDistributors(), "Could not load distributors", thunkApi.rejectWithValue),
);
export const loadStatement = createAsyncThunk<PaymentList, PaymentQuery, { rejectValue: string }>(
  "distributors/statement",
  (query, thunkApi) =>
    attempt(() => listPayments(query), "Could not load distributors", thunkApi.rejectWithValue),
);
export const loadLedger = createAsyncThunk<PaymentList, PaymentQuery, { rejectValue: string }>(
  "distributors/ledger",
  (query, thunkApi) =>
    attempt(() => listPayments(query), "Could not load distributors", thunkApi.rejectWithValue),
);
export const createDistributorRequest = createAsyncThunk<
  DistributorList | null,
  DistributorPayload,
  { rejectValue: string }
>("distributors/create", (body, thunkApi) =>
  writeThen(
    () => createDistributor(body),
    () => listDistributors(),
    "Could not save this distributor",
    thunkApi.rejectWithValue,
  ),
);
export const updateDistributorRequest = createAsyncThunk<
  DistributorList | null,
  { code: string; body: DistributorPayload },
  { rejectValue: string }
>("distributors/update", (input, thunkApi) =>
  writeThen(
    () => updateDistributor(input.code, input.body),
    () => listDistributors(),
    "Could not save this distributor",
    thunkApi.rejectWithValue,
  ),
);
type Kit = { getState: () => unknown; dispatch: ThunkDispatch<unknown, unknown, UnknownAction> };

function reloadLedgers(thunkApi: Kit) {
  void thunkApi.dispatch(loadDistributors());
  const state = thunkApi.getState() as { distributors: DistributorsState };
  if (state.distributors.statementQuery)
    void thunkApi.dispatch(loadStatement(state.distributors.statementQuery));
  if (state.distributors.ledgerQuery)
    void thunkApi.dispatch(loadLedger(state.distributors.ledgerQuery));
}

export const reversePaymentRequest = createAsyncThunk<
  DistributorOne,
  { code: string; paymentId: string; reason: string },
  { rejectValue: string }
>("distributors/reverse", async (input, thunkApi) => {
  try {
    const saved = await reversePayment(input.code, input.paymentId, input.reason);
    reloadLedgers(thunkApi);
    return saved;
  } catch (error) {
    return thunkApi.rejectWithValue(
      problemMessage(error, "Could not reverse the payment"),
    ) as unknown as DistributorOne;
  }
});

export const recordPaymentRequest = createAsyncThunk<
  DistributorOne,
  { code: string; body: PaymentPayload; key: string },
  { rejectValue: string }
>("distributors/pay", async (input, thunkApi) => {
  try {
    const saved = await recordPayment(input.code, input.body, input.key);
    reloadLedgers(thunkApi);
    return saved;
  } catch (error) {
    return thunkApi.rejectWithValue(
      problemMessage(error, "Could not record the payment"),
    ) as unknown as DistributorOne;
  }
});

export function bindDistributors(builder: ActionReducerMapBuilder<DistributorsState>) {
  builder
    .addCase(loadDistributors.pending, (state) => beginList(state.list))
    .addCase(loadDistributors.fulfilled, (state, action) => succeed(state.list, action.payload))
    .addCase(loadDistributors.rejected, (state, action) =>
      fail(state.list, rejectedText(action.payload, "Could not load distributors")),
    )
    .addCase(loadStatement.pending, (state, action) => {
      state.statementQuery = action.meta.arg;
      beginList(state.statement);
    })
    .addCase(loadStatement.fulfilled, (state, action) => succeed(state.statement, action.payload))
    .addCase(loadStatement.rejected, (state, action) =>
      fail(state.statement, rejectedText(action.payload, "Could not load distributors")),
    )
    .addCase(loadLedger.pending, (state, action) => {
      state.ledgerQuery = action.meta.arg;
      beginList(state.ledger);
    })
    .addCase(loadLedger.fulfilled, (state, action) => succeed(state.ledger, action.payload))
    .addCase(loadLedger.rejected, (state, action) =>
      fail(state.ledger, rejectedText(action.payload, "Could not load distributors")),
    )
    .addCase(createDistributorRequest.pending, (state) => beginTask(state.save))
    .addCase(updateDistributorRequest.pending, (state) => beginTask(state.save))
    .addCase(createDistributorRequest.fulfilled, (state, action) => {
      succeedTask(state.save);
      if (action.payload) succeed(state.list, action.payload);
    })
    .addCase(updateDistributorRequest.fulfilled, (state, action) => {
      succeedTask(state.save);
      if (action.payload) succeed(state.list, action.payload);
    })
    .addCase(createDistributorRequest.rejected, (state, action) =>
      fail(state.save, rejectedText(action.payload, "Could not save this distributor")),
    )
    .addCase(updateDistributorRequest.rejected, (state, action) =>
      fail(state.save, rejectedText(action.payload, "Could not save this distributor")),
    )
    .addCase(recordPaymentRequest.pending, (state) => beginTask(state.payment))
    .addCase(recordPaymentRequest.fulfilled, (state) => succeedTask(state.payment))
    .addCase(recordPaymentRequest.rejected, (state, action) =>
      fail(state.payment, rejectedText(action.payload, "Could not record the payment")),
    )
    .addCase(reversePaymentRequest.pending, (state) => beginTask(state.payment))
    .addCase(reversePaymentRequest.fulfilled, (state) => succeedTask(state.payment))
    .addCase(reversePaymentRequest.rejected, (state, action) =>
      fail(state.payment, rejectedText(action.payload, "Could not reverse the payment")),
    );
}
