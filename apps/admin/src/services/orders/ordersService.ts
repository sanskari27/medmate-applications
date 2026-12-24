import { request } from "@/services/api";
import type { CodedReason } from "@/libs/types/approvals";
import type {
  AdminOrderDetail,
  OrderDetail,
  OrderListQuery,
  OrderListResponse,
} from "@/libs/types/orders";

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
  cancelOrder(id: string, reason: CodedReason) {
    return request<OrderDetail>(`/api/v1/admin/orders/${id}/cancel`, {
      method: "POST",
      body: reason,
    });
  },
  reassignOrder(id: string, reason: string) {
    return request<OrderDetail>(`/api/v1/admin/orders/${id}/reassign`, {
      method: "POST",
      body: { reason },
    });
  },
  newDeliveryCode(id: string) {
    return request<OrderDetail>(`/api/v1/admin/orders/${id}/delivery-code`, { method: "POST" });
  },
  readPrescriptionFile(id: string, page: number) {
    return request<Blob>(`/api/v1/admin/order-prescriptions/${id}/file/${page}`, {
      responseType: "blob",
    });
  },
  readParcelPhoto(id: string) {
    return request<Blob>(`/api/v1/admin/orders/${id}/parcel-photo`, { responseType: "blob" });
  },
};
