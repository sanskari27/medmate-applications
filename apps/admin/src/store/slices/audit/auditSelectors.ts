import type { AuditState } from "./auditTypes";

type Tree = { audit: AuditState };

export const selectAudit = (state: Tree) => state.audit.list;
export const selectAuditRow = (state: Tree) => state.audit.detail;
export const selectHistory = (state: Tree) => state.audit.history;
export const selectSensitiveViews = (state: Tree) => state.audit.views;
