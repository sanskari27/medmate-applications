import type { Paged, PageQuery } from "../paged";

/** The first and the last day, such as "2026-12-24". The server takes at most 92 days. */
export type Days = { from: string; to: string };

/** One change by staff. */
export type AuditRow = {
  id: string;
  at: string;
  /** Empty for work of the system. */
  personId: string | null;
  person: string;
  roles: string[];
  action: string;
  recordType: string;
  recordId: string;
  /** As the record is called today. Orders and records about health have none. */
  recordName: string | null;
  reasonCode: string | null;
  /** The code in the words of the list. */
  reasonLabel: string | null;
  reason: string | null;
  mark: string | null;
  /** Catalogue changes have two rows, "started" and then "done" or "failed". */
  phase: string | null;
};

export type AuditValues = Record<string, unknown>;

export type AuditDetail = {
  row: AuditRow;
  before: AuditValues | null;
  after: AuditValues | null;
  /** The names of the accounts and pharmacies in the two sides, by id. */
  names: Record<string, string>;
  approvalId: string | null;
  bulkId: string | null;
  requestId: string | null;
  networkAddress: string | null;
};

export type AuditPage = Paged & { rows: AuditRow[] };

export type AuditQuery = PageQuery &
  Days & {
    person?: string;
    action?: string;
    recordType?: string;
    recordId?: string;
    mark?: string;
  };

/** One look at sensitive data. */
export type SensitiveView = {
  id: string;
  at: string;
  personId: string;
  person: string | null;
  pharmacyId: string | null;
  subjectId: string | null;
  subject: string | null;
  kind: string;
  recordId: string;
  detail: string | null;
  reason: string | null;
  refused: boolean;
};

export type SensitiveViewPage = Paged & { rows: SensitiveView[] };

export type SensitiveViewQuery = PageQuery &
  Days & { person?: string; subject?: string; kind?: string };
