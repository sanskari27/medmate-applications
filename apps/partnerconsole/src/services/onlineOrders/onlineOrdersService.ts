import type { DecisionBody, OnlineOrder } from "@/libs/utils/onlineOrdersUtils/types";
import { request, withQuery } from "@/services/http";

type OrderListBody = {
  orders: OnlineOrder[];
  stats: { orders: number; active: number; spentOnDelivered: string };
};

export async function listOnlineOrders() {
  const body = await request<OrderListBody>("/api/v1/pharmacy/online-orders");
  return body.orders;
}

/** Finished and cancelled orders, 50 on a page, newest first. */
export async function listPastOrders(page: number) {
  const body = await request<OrderListBody>(
    withQuery("/api/v1/pharmacy/online-orders/history", { page }),
  );
  return body.orders;
}

export function readOnlineOrdersOpen() {
  return request<{ open: boolean }>("/api/v1/pharmacy/online-orders/availability");
}

export function openOnlineOrders(open: boolean) {
  return request<{ open: boolean }>("/api/v1/pharmacy/online-orders/availability", {
    method: "POST",
    body: { open },
  });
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
