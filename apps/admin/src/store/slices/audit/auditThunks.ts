import { auditService } from "@/services/audit";
import { loadThunk } from "@/store/loadThunk";

export const fetchAudit = loadThunk(
  "audit/fetchList",
  auditService.list,
  "Could not load the audit log",
);
export const fetchAuditRow = loadThunk(
  "audit/fetchOne",
  auditService.detail,
  "Could not open this row",
);
/** The rows of one record, apart from the audit log page. */
export const fetchHistory = loadThunk(
  "audit/fetchHistory",
  auditService.list,
  "Could not load the history",
);
export const fetchSensitiveViews = loadThunk(
  "audit/fetchViews",
  auditService.views,
  "Could not load the views",
);
