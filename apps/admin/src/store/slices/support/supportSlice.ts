import { createSlice } from "@reduxjs/toolkit";
import type { SupportCase } from "@/libs/utils/support/model";
import { bindAsync } from "@/store/bindAsync";
import { supportInitialState, type SupportState } from "./supportTypes";
import {
  claimCase,
  createFaq,
  fetchCase,
  fetchCases,
  fetchFaqs,
  reorderFaqs,
  resolveCase,
  sendCaseMessage,
  updateFaq,
} from "./supportThunks";

function patchCase(state: SupportState, detail: SupportCase) {
  state.detail.data = detail;
  state.detail.status = "succeeded";
  state.detail.error = null;
}
const slice = createSlice({
  name: "support",
  initialState: supportInitialState,
  reducers: {},
  extraReducers: (builder) => {
    bindAsync(builder, fetchFaqs, (state) => state.faqs, "Could not load support");
    bindAsync(builder, fetchCases, (state) => state.cases, "Could not load support", {
      pending: (state, arg) => {
        state.caseArgs = arg;
      },
    });
    bindAsync(builder, fetchCase, (state) => state.detail, "Could not load this case", {
      pending: (state, arg) => {
        state.detailId = arg;
      },
    });
    bindAsync(builder, createFaq, (state) => state.createFaq, "Could not load support");
    bindAsync(builder, updateFaq, (state) => state.updateFaq, "Could not load support");
    bindAsync(builder, reorderFaqs, (state) => state.reorder, "Could not load support");
    bindAsync(builder, sendCaseMessage, (state) => state.send, "Could not update this case");
    bindAsync(builder, claimCase, (state) => state.claim, "Could not update this case", {
      fulfilled: patchCase,
    });
    bindAsync(builder, resolveCase, (state) => state.resolve, "Could not update this case", {
      fulfilled: patchCase,
    });
  },
});
export const supportReducer = slice.reducer;
