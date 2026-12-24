import { createAsyncThunk } from "@reduxjs/toolkit";
import { problemMessage } from "@/libs/utils/problemMessage";
import type { CaseQuery } from "@/libs/utils/support/model";
import { supportService } from "@/services/support";
import { loadThunk } from "@/store/loadThunk";
import { reloadRecord } from "@/store/reloadRecord";
import { selectCase } from "./supportSelectors";

export const fetchFaqs = loadThunk(
  "support/faqs",
  (_: void) => supportService.faqs(),
  "Could not load support",
);
export const fetchCases = loadThunk(
  "support/cases",
  (query: CaseQuery) => supportService.cases(query),
  "Could not load support",
);
export const fetchCase = loadThunk(
  "support/case",
  (id: string) => supportService.caseDetail(id),
  "Could not load this case",
);

export const createFaq = createAsyncThunk(
  "support/createFaq",
  async (body: { question: string; answer: string }, api) => {
    try {
      const faq = await supportService.createFaq(body);
      await api.dispatch(fetchFaqs());
      return faq;
    } catch (error) {
      return api.rejectWithValue(problemMessage(error, "Could not load support"));
    }
  },
);
export const updateFaq = createAsyncThunk(
  "support/updateFaq",
  async (arg: { id: string; question: string; answer: string; published: boolean }, api) => {
    try {
      const faq = await supportService.updateFaq(arg.id, arg);
      await api.dispatch(fetchFaqs());
      return faq;
    } catch (error) {
      return api.rejectWithValue(problemMessage(error, "Could not load support"));
    }
  },
);
export const reorderFaqs = createAsyncThunk("support/reorder", async (ids: string[], api) => {
  try {
    const faqs = await supportService.reorderFaqs(ids);
    await api.dispatch(fetchFaqs());
    return faqs;
  } catch (error) {
    return api.rejectWithValue(problemMessage(error, "Could not load support"));
  }
});
export const sendCaseMessage = createAsyncThunk(
  "support/send",
  async (arg: { id: string; text: string }, api) => {
    try {
      const message = await supportService.sendMessage(arg.id, arg.text);
      await api.dispatch(reloadRecord(fetchCase, selectCase, arg.id));
      return message;
    } catch (error) {
      return api.rejectWithValue(problemMessage(error, "Could not update this case"));
    }
  },
);
export const claimCase = createAsyncThunk("support/claim", async (id: string, api) => {
  try {
    return await supportService.claim(id);
  } catch (error) {
    return api.rejectWithValue(problemMessage(error, "Could not update this case"));
  }
});
export const resolveCase = createAsyncThunk("support/resolve", async (id: string, api) => {
  try {
    return await supportService.resolve(id);
  } catch (error) {
    return api.rejectWithValue(problemMessage(error, "Could not update this case"));
  }
});
