import { request } from "@/services/api";
import type { AdminOrderDetail, OrderListQuery, OrderListResponse } from "@/libs/types/orders";

function listParams(query: OrderListQuery) {
  const params: Record<string, string | number> = { page: query.page, size: query.size };
  if (query.q?.trim()) params.q = query.q.trim();
  if (query.status) params.status = query.status;
  if (query.paymentStatus) params.paymentStatus = query.paymentStatus;
  if (query.paymentMethod) params.paymentMethod = query.paymentMethod;
  if (query.deliveryType) params.deliveryType = query.deliveryType;
  if (query.prescription && query.prescription !== "any") params.prescription = query.prescription;
  if (query.from) params.from = query.from;
  if (query.to) params.to = query.to;
  if (query.sort && query.sort !== "newest") params.sort = query.sort;
  return params;
}

export const ordersService = {
  listOrders(query: OrderListQuery) {
    return request<OrderListResponse>("/api/v1/admin/orders", { params: listParams(query) });
  },
  orderDetail(id: string) {
    return request<AdminOrderDetail>(`/api/v1/admin/orders/${id}`);
  },
  readPrescriptionFile(id: string) {
    return request<Blob>(`/api/v1/admin/order-prescriptions/${id}/file`, { responseType: "blob" });
  },
  readParcelPhoto(id: string) {
    return request<Blob>(`/api/v1/admin/orders/${id}/parcel-photo`, { responseType: "blob" });
  },
};
