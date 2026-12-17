import type { DecisionBody, OnlineOrder } from "@/libs/utils/onlineOrdersUtils/types";
import { request } from "@/services/http";

type OrderListBody = {
  orders: OnlineOrder[];
  stats: { orders: number; active: number; spentOnDelivered: string };
};

export async function listOnlineOrders() {
  const body = await request<OrderListBody>("/api/v1/pharmacy/online-orders");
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

export function readOnlineAccept() {
  return request<{ accept: boolean }>("/api/v1/pharmacy/online-accept");
}

export function saveOnlineAccept(accept: boolean) {
  return request<{ accept: boolean }>("/api/v1/pharmacy/online-accept", {
    method: "POST",
    body: { accept },
  });
}
