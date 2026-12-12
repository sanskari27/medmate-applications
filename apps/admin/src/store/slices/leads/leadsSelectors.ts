import type { LeadsState } from "./leadsTypes";
type Tree = { leads: LeadsState };
export const selectLeads = (state: Tree) => state.leads.list;
export const selectLead = (state: Tree) => state.leads.detail;
export const selectLeadMark = (state: Tree) => state.leads.mark;
