import { createAsyncThunk, type ActionReducerMapBuilder } from "@reduxjs/toolkit";
import type { CasePage, Faq, SupportCase } from "@/libs/utils/supportUtils/model";
import {
  beginList,
  beginTask,
  fail,
  idle,
  rejectedText,
  succeed,
  succeedTask,
} from "@/libs/types/asyncState";
import { problemMessage } from "@/libs/utils/problemMessage";
import {
  createCase,
  listCases,
  listFaqs,
  readCase,
  resolveCase,
  sendCaseMessage,
} from "@/services/support";
import { attempt } from "@/store/attempt";
import type { SupportState } from "./supportSlice";

export const loadFaqs = createAsyncThunk<Faq[], void, { rejectValue: string }>(
  "support/faqs",
  (_arg, thunkApi) => attempt(() => listFaqs(), "Could not load support", thunkApi.rejectWithValue),
);
export const loadCases = createAsyncThunk<
  CasePage,
  { page: number; size: number },
  { rejectValue: string }
>("support/cases", (query, thunkApi) =>
  attempt(
    () => listCases(query.page, query.size),
    "Could not load support",
    thunkApi.rejectWithValue,
  ),
);
export const loadCase = createAsyncThunk<SupportCase, string, { rejectValue: string }>(
  "support/case",
  (id, thunkApi) =>
    attempt(() => readCase(id), "Could not load this chat", thunkApi.rejectWithValue),
);
export const createCaseRequest = createAsyncThunk<
  SupportCase,
  { kind: "ticket" | "chat"; subject: string; category?: string; details?: string },
  { rejectValue: string }
>("support/create", async (body, thunkApi) => {
  try {
    const saved = await createCase(body);
    const query = (thunkApi.getState() as unknown as { support: SupportState }).support.casesQuery;
    if (query) void thunkApi.dispatch(loadCases(query));
    return saved;
  } catch (error) {
    return thunkApi.rejectWithValue(
      problemMessage(error, "Could not update this chat"),
    ) as unknown as SupportCase;
  }
});
export const sendCaseMessageRequest = createAsyncThunk<
  null,
  { id: string; text: string },
  { rejectValue: string }
>("support/message", async (input, thunkApi) => {
  try {
    await sendCaseMessage(input.id, input.text);
    void thunkApi.dispatch(loadCase(input.id));
    const query = (thunkApi.getState() as unknown as { support: SupportState }).support.casesQuery;
    if (query) void thunkApi.dispatch(loadCases(query));
    return null;
  } catch (error) {
    return thunkApi.rejectWithValue(
      problemMessage(error, "Could not update this chat"),
    ) as unknown as null;
  }
});
export const resolveCaseRequest = createAsyncThunk<null, string, { rejectValue: string }>(
  "support/resolve",
  async (id, thunkApi) => {
    try {
      await resolveCase(id);
      void thunkApi.dispatch(loadCase(id));
      const query = (thunkApi.getState() as unknown as { support: SupportState }).support
        .casesQuery;
      if (query) void thunkApi.dispatch(loadCases(query));
      return null;
    } catch (error) {
      return thunkApi.rejectWithValue(
        problemMessage(error, "Could not update this chat"),
      ) as unknown as null;
    }
  },
);

export function bindSupport(builder: ActionReducerMapBuilder<SupportState>) {
  builder
    .addCase(loadFaqs.pending, (state) => beginList(state.faqs))
    .addCase(loadFaqs.fulfilled, (state, action) => succeed(state.faqs, action.payload))
    .addCase(loadFaqs.rejected, (state, action) =>
      fail(state.faqs, rejectedText(action.payload, "Could not load support")),
    )
    .addCase(loadCases.pending, (state, action) => {
      state.casesQuery = action.meta.arg;
      beginList(state.cases);
    })
    .addCase(loadCases.fulfilled, (state, action) => succeed(state.cases, action.payload))
    .addCase(loadCases.rejected, (state, action) =>
      fail(state.cases, rejectedText(action.payload, "Could not load support")),
    )
    .addCase(loadCase.pending, (state, action) => {
      if (state.openId !== action.meta.arg) state.detail = idle();
      state.openId = action.meta.arg;
      beginList(state.detail);
    })
    .addCase(loadCase.fulfilled, (state, action) => succeed(state.detail, action.payload))
    .addCase(loadCase.rejected, (state, action) =>
      fail(state.detail, rejectedText(action.payload, "Could not load this chat")),
    )
    .addCase(createCaseRequest.pending, (state) => beginTask(state.save))
    .addCase(sendCaseMessageRequest.pending, (state) => beginTask(state.save))
    .addCase(resolveCaseRequest.pending, (state) => beginTask(state.save))
    .addCase(createCaseRequest.fulfilled, (state) => succeedTask(state.save))
    .addCase(sendCaseMessageRequest.fulfilled, (state) => succeedTask(state.save))
    .addCase(resolveCaseRequest.fulfilled, (state) => succeedTask(state.save))
    .addCase(createCaseRequest.rejected, (state, action) =>
      fail(state.save, rejectedText(action.payload, "Could not update this chat")),
    )
    .addCase(sendCaseMessageRequest.rejected, (state, action) =>
      fail(state.save, rejectedText(action.payload, "Could not update this chat")),
    )
    .addCase(resolveCaseRequest.rejected, (state, action) =>
      fail(state.save, rejectedText(action.payload, "Could not update this chat")),
    );
}
