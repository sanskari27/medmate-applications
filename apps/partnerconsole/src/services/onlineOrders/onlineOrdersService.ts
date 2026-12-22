import type { DecisionBody, OnlineOrder } from "@/libs/utils/onlineOrdersUtils/types";
import { request, withQuery } from "@/services/http";

type OrderListBody = {
  orders: OnlineOrder[];
  stats: { orders: number; active: number; spentOnDelivered: string };
};

export type OnlineOrderQuery = {
  q?: string;
  status?: string;
  paymentStatus?: string;
  paymentMethod?: string;
  deliveryType?: string;
  prescription?: string;
  from?: string;
  to?: string;
  minPayable?: string;
  maxPayable?: string;
  city?: string;
};

export async function listOnlineOrders(query: OnlineOrderQuery = {}) {
  const body = await request<OrderListBody>(withQuery("/api/v1/pharmacy/online-orders", query));
  return body.orders;
}

export function readOnlineOrder(id: string) {
  return request<OnlineOrder>(`/api/v1/pharmacy/online-orders/${id}`);
}

export function decideOnlineOrder(id: string, body: DecisionBody) {
  return request<OnlineOrder>(`/api/v1/pharmacy/online-orders/${id}/decision`, {
    method: "POST",
    body,
  });
}
