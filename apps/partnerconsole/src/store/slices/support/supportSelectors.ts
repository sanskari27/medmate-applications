import { createSelector } from "@reduxjs/toolkit";
import {
  caseRows,
  caseTotal,
  type CasePage,
  type SupportCase,
} from "@/libs/utils/supportUtils/model";
import type { SupportState } from "./supportSlice";
export const selectFaqs = (state: { support: SupportState }) => state.support.faqs;
export const selectCases = (state: { support: SupportState }) => state.support.cases;
export const selectSupportTickets = createSelector(selectCases, (cases) =>
  caseRows((cases.data ?? undefined) as CasePage | SupportCase[] | undefined),
);
export const selectSupportTicketTotal = createSelector(selectCases, (cases) =>
  caseTotal((cases.data ?? undefined) as CasePage | SupportCase[] | undefined),
);
export const selectCaseDetail = (state: { support: SupportState }) => state.support.detail;
export const selectSupportSave = (state: { support: SupportState }) => state.support.save;
export const selectCasesQuery = (state: { support: SupportState }) => state.support.casesQuery;
export const selectOpenCaseId = (state: { support: SupportState }) => state.support.openId;
