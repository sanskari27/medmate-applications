import { createAsyncThunk } from "@reduxjs/toolkit";
import { problemMessage } from "@/libs/utils/problemMessage";
import { supportService } from "@/services/support";
import { loadThunk } from "@/store/loadThunk";
import type { SupportState } from "./supportTypes";

export const fetchFaqs = loadThunk(
  "support/faqs",
  (_: void) => supportService.faqs(),
  "Could not load support",
);
export const fetchCases = loadThunk(
  "support/cases",
  (query: { page: number; size: number }) => supportService.cases(query),
  "Could not load support",
);
export const fetchCase = loadThunk(
  "support/case",
  (id: string) => supportService.caseDetail(id),
  "Could not load this case",
);

async function refreshCases(api: {
  getState: () => unknown;
  dispatch: (action: unknown) => Promise<unknown>;
}) {
  const args = (api.getState() as { support: SupportState }).support.caseArgs;
  if (args) await api.dispatch(fetchCases(args));
}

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
      await api.dispatch(fetchCase(arg.id));
      await refreshCases(api);
      return message;
    } catch (error) {
      return api.rejectWithValue(problemMessage(error, "Could not update this case"));
    }
  },
);
export const claimCase = createAsyncThunk("support/claim", async (id: string, api) => {
  try {
    const item = await supportService.claim(id);
    await refreshCases(api);
    return item;
  } catch (error) {
    return api.rejectWithValue(problemMessage(error, "Could not update this case"));
  }
});
export const resolveCase = createAsyncThunk("support/resolve", async (id: string, api) => {
  try {
    const item = await supportService.resolve(id);
    await refreshCases(api);
    return item;
  } catch (error) {
    return api.rejectWithValue(problemMessage(error, "Could not update this case"));
  }
});
