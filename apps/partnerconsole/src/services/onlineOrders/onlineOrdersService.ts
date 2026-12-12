import type {
  DecisionBody,
  OnlineOrder,
  OnlineOrderList,
} from "@/libs/utils/onlineOrdersUtils/types";
import { request } from "@/services/http";

export function listOnlineOrders() {
  return request<OnlineOrderList>("/api/v1/pharmacy/online-orders");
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
