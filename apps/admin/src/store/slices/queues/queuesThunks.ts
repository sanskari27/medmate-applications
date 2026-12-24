import type { QueueKey } from "@/libs/types/queues";
import { caseTotal } from "@/libs/utils/support/model";
import { approvalsService } from "@/services/approvals";
import { leadsService } from "@/services/leads";
import { medicineRequestsService } from "@/services/medicineRequests";
import { orderPrescriptionsService } from "@/services/orderPrescriptions";
import { ordersService } from "@/services/orders";
import { prescriptionsService } from "@/services/prescriptions";
import { reviewsService } from "@/services/reviews";
import { riderCashService } from "@/services/riderCash";
import { ridersService } from "@/services/riders";
import { supportService } from "@/services/support";
import { loadThunk } from "@/store/loadThunk";

// The shortest page that still carries the true total.
const one = { page: 1, size: 1 } as const;

const open: Record<QueueKey, () => Promise<{ total: number }>> = {
  approvals: () => approvalsService.list({ ...one, state: "waiting" }),
  bankChanges: () => ridersService.listRiders({ ...one, status: "bank_hold" }),
  stuckOrders: () => ordersService.listOrders({ ...one, status: "STUCK" }),
  applications: () => reviewsService.listApplications(one),
  riderApplications: () => ridersService.listRiders({ ...one, status: "pending" }),
  prescriptions: () => prescriptionsService.list({ ...one, status: "pending" }),
  orderPrescriptions: () => orderPrescriptionsService.list({ ...one, status: "pending" }),
  medicineRequests: () => medicineRequestsService.list({ ...one, status: "pending" }),
  cashouts: () => riderCashService.cashouts({ ...one, status: "requested", q: "" }),
  cases: async () => ({
    total: caseTotal(await supportService.cases({ ...one, status: "waiting" })),
  }),
  leads: () => leadsService.list({ ...one, status: "new", site: "", type: "" }),
};

export const fetchQueueCount = loadThunk(
  "queues/fetchCount",
  async (queue: QueueKey) => (await open[queue]()).total,
  "Could not count this queue",
);
