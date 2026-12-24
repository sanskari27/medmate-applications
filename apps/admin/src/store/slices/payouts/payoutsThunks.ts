import type { PageQuery } from "@/libs/types/paged";
import type { DueQuery, OrderFilters, PaymentFilters, StatementQuery } from "@/libs/types/payouts";
import { payoutsService } from "@/services/payouts";
import { loadThunk } from "@/store/loadThunk";

export const fetchDue = loadThunk(
  "payouts/fetchDue",
  (query: DueQuery) => payoutsService.due(query),
  "Could not load payouts",
);

export const fetchPayments = loadThunk(
  "payouts/fetchPayments",
  (query: PaymentFilters & PageQuery) => payoutsService.payments(query),
  "Could not load payments",
);

export const fetchPayment = loadThunk(
  "payouts/fetchPayment",
  (id: string) => payoutsService.payment(id),
  "Could not open this payment",
);

export const fetchShop = loadThunk(
  "payouts/fetchShop",
  (id: string) => payoutsService.shop(id),
  "Could not open the payouts of this pharmacy",
);

export const fetchShopOrders = loadThunk(
  "payouts/fetchOrders",
  (query: OrderFilters & PageQuery) => payoutsService.orders(query),
  "Could not load the orders",
);

/** The key is "pharmacy/payout", one text for `reloadRecord`. */
export const fetchOrderPayout = loadThunk(
  "payouts/fetchOrder",
  (key: string) => {
    const [pharmacyId, id] = key.split("/") as [string, string];
    return payoutsService.order(pharmacyId, id);
  },
  "Could not open this order",
);

export const fetchStatement = loadThunk(
  "payouts/fetchStatement",
  (query: StatementQuery) => payoutsService.statement(query),
  "Could not load the statement",
);
