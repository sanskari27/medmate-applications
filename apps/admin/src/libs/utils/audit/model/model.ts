import type { Right } from "@/libs/types";
import type { AuditRow, AuditValues, Days, SensitiveView } from "@/libs/types/audit";
import { codeLabel } from "@/libs/utils/codeLabel";
import { addDays, displayDateTime, isoToKolkataInput, validDay } from "@/libs/utils/dateUtils";
import { MESSAGE_TYPES } from "@/libs/utils/messages/model";
import { slotLabel as pharmacySlot } from "@/libs/utils/pharmacy/ownerModel";
import { slotLabel as riderSlot } from "@/libs/utils/riders/model";

/** The server refuses a longer period. */
export const MAX_DAYS = 92;

const ACTIONS: Record<string, string> = {
  "admin.create": "Add an admin",
  "admin.disable": "Remove an admin",
  "admin.enable": "Enable an admin",
  "admin.recovery_codes": "Create recovery codes",
  "admin.recovery_used": "Use a recovery code",
  "admin.suspend": "Suspend an admin",
  "admin.suspend_lift": "End a suspension early",
  "approval.approve": "Approve request",
  "approval.expire": "Request expired",
  "approval.fail": "Request failed",
  "approval.reject": "Reject request",
  "approval.request": "Ask for approval",
  "approval.withdraw": "Withdraw request",
  "audit.subject_search": "Search views by phone",
  "audit.views_read": "Read sensitive views",
  "bank.confirm": "Confirm bank change",
  "bank.refuse": "Refuse bank change",
  "case.release": "Return case to the queue",
  "case.reply": "Reply to case",
  "case.resolve": "Resolve case",
  "case.take": "Pick up case",
  "cash.correct": "Correct rider cash",
  "chat.delete": "Delete chat message",
  "chat.direct": "Open a direct chat",
  "chat.edit": "Edit chat message",
  "chat.group": "Create a chat group",
  "chat.member": "Change chat group members",
  "chat.message": "Send a chat message",
  "chat.read": "Read a chat thread",
  "cash.deposit": "Record cash deposit",
  "cash.repaid": "Record repayment of a rider",
  "cash.shortage": "Record missing cash",
  "cashout.approve": "Release cash-out",
  "cashout.correct": "Return cash-out to the wallet",
  "cashout.paid": "Mark cash-out as paid",
  "cashout.reject": "Reject cash-out",
  "cashout.sent": "Mark cash-out as sent",
  "catalog.change": "Change catalogue",
  "channel.alert": "Channel alert",
  "clinical.order_approve": "Verify order prescription",
  "clinical.order_reject": "Reject order prescription",
  "clinical.request_decide": "Decide medicine request",
  "clinical.upload_approve": "Approve prescription",
  "clinical.upload_reject": "Reject prescription",
  "coupon.change": "Change coupon",
  "coupon.stop": "Stop coupon",
  "faq.change": "Change FAQ",
  "lead.stage": "Change lead status",
  "message.failed": "Message failed",
  "message.search": "Search send log by person",
  "message.sent": "Message sent",
  "order.cancel": "Cancel order",
  "order.code_sent": "Send new delivery code",
  "order.reassign": "Reassign order",
  "payout.approve": "Approve payment",
  "payout.bank_set": "Record bank details",
  "payout.correct": "Correct payout",
  "payout.failed": "Mark payment as failed",
  "payout.hold": "Put payout on hold",
  "payout.paid": "Mark payment as paid",
  "payout.prepare": "Prepare payment",
  "payout.release": "Release payout hold",
  "payout.sent": "Mark payment as sent",
  "payout.withdraw": "Withdraw payment",
  "pharmacy.approve": "Approve pharmacy",
  "pharmacy.change_approve": "Approve pharmacy change",
  "pharmacy.change_reject": "Reject pharmacy change",
  "pharmacy.compliance_approve": "Pass compliance review",
  "pharmacy.lock": "Block pharmacy",
  "pharmacy.lock_request": "Ask to block pharmacy",
  "pharmacy.reject": "Reject pharmacy",
  "pharmacy.unlock": "Unblock pharmacy",
  "prep.change": "Change opening stock",
  "prep.create": "Create opening stock",
  "prep.delete": "Delete opening stock",
  "prep.move": "Move opening stock",
  "rider.approve": "Approve rider",
  "rider.rates": "Change rider rates",
  "rider.reject": "Reject rider",
  "section.change": "Change app section",
  "section.publish": "Publish app section",
  "staff.change": "Change staff member",
  "staff.create": "Create staff member",
  "staff.disable": "Disable staff member",
  "staff.email_set": "Email address for alerts",
  "staff.enable": "Enable staff member",
  "staff.registration": "Record pharmacist registration",
  "staff.roles": "Change staff roles",
  "staff.sessions_end": "End all sessions",
};

type Target = { to: string; right: Right };
type RecordType = { label: string; path?: string; right?: Right };

const RECORDS: Record<string, RecordType> = {
  section: { label: "App section" },
  case: { label: "Case", path: "/support/cases", right: "support:read" },
  chat: { label: "Chat" },
  cashout: { label: "Cash-out", path: "/cash-outs", right: "payouts:read" },
  channel: { label: "Channel" },
  coupon: { label: "Coupon" },
  faq: { label: "FAQ" },
  lead: { label: "Lead", path: "/leads", right: "leads:act" },
  medicine_request: {
    label: "Medicine request",
    path: "/medicine-requests",
    right: "prescriptions:act",
  },
  prep_sheet: { label: "Opening stock", path: "/inventory-prep", right: "catalog:act" },
  order: { label: "Order", path: "/orders", right: "orders:read" },
  payment: { label: "Pharmacy payment", path: "/payouts/payments", right: "payouts:read" },
  payout: { label: "Payout" },
  payout_hold: { label: "Payout hold" },
  pharmacy: { label: "Pharmacy", path: "/pharmacies", right: "pharmacies:read" },
  prescription: { label: "Prescription", path: "/prescriptions", right: "prescriptions:act" },
  product: { label: "Product" },
  rider: { label: "Rider", path: "/riders", right: "rider-bank:read" },
  rider_rates: { label: "Rider rates" },
  send_log: { label: "Send log" },
  sensitive_views: { label: "Sensitive views" },
  staff: { label: "Staff member", path: "/users", right: "staff:read" },
};

const PHASES: Record<string, string> = { failed: "Not saved", started: "Started" };

const MARKS: Record<string, string> = {
  bulk: "Bulk action",
  single_admin: "One admin alone",
  system: "System",
  urgent: "Urgent",
};

const KINDS: Record<string, string> = {
  export: "Export",
  health_profile: "Health profile",
  medicine_request: "Medicine request",
  patient: "Patient record",
  pharmacy_document: "Pharmacy document",
  "pharmacy.number_view": "Pharmacy number",
  prescription: "Prescription",
  rider_document: "Rider document",
  "rider.number_view": "Rider number",
  "staff.number_view": "Staff number",
  staff_document: "Staff document",
  support_photo: "Support photo",
};

type Option = readonly [value: string, label: string];

function options(names: [string, string][]): Option[] {
  return [["", "All"], ...names.sort((a, b) => a[1].localeCompare(b[1]))];
}

export const ACTION_OPTIONS = options(Object.entries(ACTIONS));
export const RECORD_OPTIONS = options(
  Object.entries(RECORDS).map(([key, record]) => [key, record.label]),
);
export const MARK_OPTIONS = options(Object.entries(MARKS));
export const KIND_OPTIONS = options(Object.entries(KINDS));

/** An action of a newer server shows its own name in words. */
export function actionLabel(action: string): string {
  return ACTIONS[action] ?? codeLabel(action.replace(/\./g, "_"));
}

export function recordLabel(type: string): string {
  return RECORDS[type]?.label ?? codeLabel(type);
}

/** Only the catalogue has phases. "done" is the normal end and needs no label. */
export function phaseLabel(phase: string | null): string | null {
  return PHASES[phase ?? ""] ?? null;
}

export function markLabel(mark: string): string {
  return MARKS[mark] ?? codeLabel(mark);
}

export function kindLabel(kind: string): string {
  return KINDS[kind] ?? codeLabel(kind);
}

/** The start of each long id. The page of the change shows the whole ones. */
export function shortRecordId(id: string): string {
  return id
    .split(",")
    .map((part) => (/^[0-9a-f]{8}-[0-9a-f-]{27}$/i.test(part) ? part.slice(0, 8) : part))
    .join(", ");
}

/** The page of a record, when it has one. */
export function recordTarget(type: string, id: string | null): Target | null {
  const { path, right } = RECORDS[type] ?? {};
  return path && right && id ? { to: `${path}/${id}`, right } : null;
}

/** The page that shows what somebody looked at. */
export function viewTarget(view: SensitiveView): Target | null {
  if (view.kind.startsWith("rider")) return recordTarget("rider", view.subjectId);
  if (view.kind.startsWith("staff")) return recordTarget("staff", view.subjectId);
  if (view.kind.startsWith("pharmacy")) return recordTarget("pharmacy", view.pharmacyId);
  if (view.kind === "support_photo") {
    return recordTarget("case", view.detail?.replace(/^case /, "") ?? null);
  }
  // The file of an order is a view of kind "prescription" with the id of the order.
  if (view.detail === "order") return recordTarget("order", view.recordId);
  return recordTarget(view.kind, view.recordId);
}

const NUMBERS: Record<string, string> = {
  aadhaarNumber: "Aadhaar",
  accountNumber: "Account number",
  drivingLicenceNumber: "Driving licence",
  drugLicenceNo: "Drug licence number",
  fssaiNo: "FSSAI number",
  gstin: "GSTIN",
  pan: "PAN",
  newAccountNumber: "New account number",
  newUpiId: "New UPI",
  panNumber: "PAN",
  registrationCertificateNumber: "Registration certificate",
  tradeLicenceNo: "Trade licence number",
  upiId: "UPI",
};

/** Which part of the record was open: a page, a document or a number. */
export function viewDetail({ kind, detail }: SensitiveView): string {
  // The link to the case says it already.
  if (!detail || kind === "support_photo") return "";
  if (kind === "pharmacy_document") return pharmacySlot(detail);
  if (kind === "rider_document") {
    return detail.startsWith("photo ") ? "Vehicle photo" : riderSlot(detail);
  }
  if (detail === "order") return "File of an order";
  return NUMBERS[detail] ?? fieldLabel(detail);
}

/** Today in India and the days before it. */
export function lastDays(count: number, now = Date.now()): Days {
  const to = isoToKolkataInput(new Date(now).toISOString()).slice(0, 10);
  return { from: addDays(to, 1 - count), to };
}

/** The longest period that ends on this day. */
export function periodUntil(to: string): Days {
  return { from: addDays(to, 1 - MAX_DAYS), to };
}

/** The last day before this period. */
export function dayBeforePeriod({ from }: Days): string {
  return addDays(from, -1);
}

/** The days of the page address, and the last 30 days for each one that is missing or wrong. */
export function periodOf({ from, to }: Days): Days {
  const month = lastDays(30);
  return { from: validDay(from, month.from), to: validDay(to, month.to) };
}

/** The roles that the person had at that time. */
export function rolesLabel(row: AuditRow): string {
  return row.roles.map(codeLabel).join(", ");
}

/** "reviewStatus" and "delivery_code" as words. */
export function fieldLabel(field: string): string {
  const words = field
    .replace(/([a-z0-9])([A-Z])/g, "$1 $2")
    .replace(/_/g, " ")
    .toLowerCase()
    .replace(/\b(faq|gst|gstin|mrp|pan|upi)\b/g, (name) => name.toUpperCase());
  return words.charAt(0).toUpperCase() + words.slice(1);
}

/** Fields that hold a code of the program. In any other field a person typed the text. */
const CODES = new Set([
  "approval",
  "bankChange",
  "discountType",
  "kind",
  "lockRequest",
  "pharmacyScope",
  "reviewStatus",
  "roles",
  "status",
]);

/** Codes that do not read as words. */
const CODE_NAMES: Record<string, string> = { ...MESSAGE_TYPES, ...KINDS, pct: "Percent" };

/** The names of the accounts and pharmacies in the values, by id. */
type Names = Record<string, string>;

/** A stored value as text. Codes become words, and an id gets the name of its record. */
export function valueText(value: unknown, field = "", names: Names = {}): string {
  if (value === null || value === undefined || value === "") return "—";
  if (value === true) return "Yes";
  if (value === false) return "No";
  if (Array.isArray(value)) {
    if (value.length === 0) return "—";
    return value
      .map((item) => valueText(item, field, names))
      .join(value.some((item) => typeof item === "object") ? "\n" : ", ");
  }
  if (typeof value === "object") {
    return Object.entries(value)
      .map(([key, item]) => `${fieldLabel(key)}: ${valueText(item, key, names)}`)
      .join(" · ");
  }
  const text = String(value);
  if (names[text]) return `${names[text]} (${shortRecordId(text)})`;
  if (CODES.has(field)) return CODE_NAMES[text] ?? codeLabel(text.toLowerCase());
  return /^\d{4}-\d{2}-\d{2}T[\d:.]+Z$/.test(text) ? displayDateTime(text) : text;
}

export type Change = { field: string; before: string; after: string };

/** One line for each changed field, from both sides. */
export function changes(
  before: AuditValues | null,
  after: AuditValues | null,
  names?: Names,
): Change[] {
  const fields = [...new Set([...Object.keys(before ?? {}), ...Object.keys(after ?? {})])];
  return fields.sort().map((field) => ({
    field: fieldLabel(field),
    before: valueText(before?.[field], field, names),
    after: valueText(after?.[field], field, names),
  }));
}
