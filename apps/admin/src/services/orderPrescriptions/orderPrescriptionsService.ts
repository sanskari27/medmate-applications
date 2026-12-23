import { request } from "@/services/api";
import type {
  DecisionBody,
  OrderPrescriptionFilter,
  StaffOrder,
  StaffOrderList,
} from "@/libs/types/orderPrescriptions";

export const orderPrescriptionsService = {
  list(status: OrderPrescriptionFilter) {
    return request<StaffOrderList>("/api/v1/admin/order-prescriptions", { params: { status } });
  },
  detail(id: string) {
    return request<StaffOrder>(`/api/v1/admin/order-prescriptions/${id}`);
  },
  decide(id: string, body: DecisionBody) {
    return request<StaffOrder>(`/api/v1/admin/order-prescriptions/${id}/decision`, {
      method: "POST",
      body,
    });
  },
  readFile(id: string, page: number) {
    return request<Blob>(`/api/v1/admin/order-prescriptions/${id}/file/${page}`, {
      responseType: "blob",
    });
  },
};
