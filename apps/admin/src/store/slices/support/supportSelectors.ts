import type { SupportState } from "./supportTypes";
type Tree = { support: SupportState };
export const selectFaqs = (state: Tree) => state.support.faqs;
export const selectCases = (state: Tree) => state.support.cases;
export const selectCase = (state: Tree) => state.support.detail;
export const selectCaseClaim = (state: Tree) => state.support.claim;
export const selectCaseResolve = (state: Tree) => state.support.resolve;
