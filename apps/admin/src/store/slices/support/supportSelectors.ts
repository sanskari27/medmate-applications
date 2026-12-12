import { createSelector } from "@reduxjs/toolkit";
import { caseRows, caseTotal } from "@/libs/utils/support/model";
import type { SupportState } from "./supportTypes";
type Tree = { support: SupportState };
export const selectFaqs = (state: Tree) => state.support.faqs;
export const selectCases = (state: Tree) => state.support.cases;
export const selectSupportTickets = createSelector(selectCases, (cases) =>
  caseRows(cases.data ?? undefined),
);
export const selectSupportTicketTotal = createSelector(selectCases, (cases) =>
  caseTotal(cases.data ?? undefined),
);
export const selectCase = (state: Tree) => state.support.detail;
export const selectCaseSend = (state: Tree) => state.support.send;
export const selectCaseClaim = (state: Tree) => state.support.claim;
export const selectCaseResolve = (state: Tree) => state.support.resolve;
