/** The queues whose number of open items a server route can answer. */
export type QueueKey =
  | "approvals"
  | "bankChanges"
  | "stuckOrders"
  | "applications"
  | "riderApplications"
  | "prescriptions"
  | "orderPrescriptions"
  | "medicineRequests"
  | "cashouts"
  | "cases"
  | "leads";
