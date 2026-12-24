import type { ApprovalReceipt } from "@/libs/types/approvals";
import type {
  AddAdminBody,
  AddPersonBody,
  PersonStep,
  StaffPage,
  StaffPerson,
  StaffQuery,
} from "@/libs/utils/users/model";
import { request } from "@/services/api";

function post<Answer>(path: string, body?: unknown) {
  return request<Answer>(path, { method: "POST", body });
}

async function reveal(path: string, reason: string) {
  const { value } = await post<{ value: string }>(path, { reason });
  return value;
}

export const usersService = {
  list(query: StaffQuery) {
    return request<StaffPage>("/staff", { params: query });
  },
  add(body: AddPersonBody) {
    return post<StaffPerson>("/staff", body);
  },
  /** Another admin must agree. */
  addAdmin(body: AddAdminBody) {
    return post<ApprovalReceipt>("/staff/admins", body);
  },
  person(id: string) {
    return request<StaffPerson>(`/staff/${id}`);
  },
  act(id: string, step: PersonStep): Promise<unknown> {
    const path = `/staff/${id}`;
    switch (step.kind) {
      case "change":
        return request(path, { method: "PATCH", body: step.body });
      case "disable":
        return post(`${path}/disable`, step.reason);
      case "removal":
        return post<ApprovalReceipt>(`${path}/removal-request`, step.reason);
      case "suspend":
        return post(`${path}/suspend`, step.reason);
      case "confirm":
        return post(`${path}/suspend/confirm`);
      case "enable":
        return post(`${path}/enable`, { reason: step.reason });
      case "enableRequest":
        return post<ApprovalReceipt>(`${path}/enable-request`, { reason: step.reason });
      case "lift":
        return post(`${path}/suspend/lift`, { reason: step.reason });
      case "endSessions":
        return post(`${path}/sessions/end`, { reason: step.reason });
      case "registration":
        return post(`${path}/registration`, step.body);
    }
  },
  /** The full mobile number. Never put it in the store. */
  number(id: string, reason: string) {
    return reveal(`/staff/${id}/phone`, reason);
  },
  /** The same for the number in a request to add an admin. */
  requestNumber(requestId: string, reason: string) {
    return reveal(`/staff/requests/${requestId}/phone`, reason);
  },
  /** The server writes down each view. */
  proof(id: string) {
    return request<Blob>(`/staff/${id}/registration/proof`, { responseType: "blob" });
  },
};
