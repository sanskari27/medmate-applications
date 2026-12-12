import type {
  DepartmentList,
  DepartmentOne,
  DepartmentPayload,
} from "@/libs/utils/departmentsUtils/model";
import { request } from "@/services/http";

export function listDepartments() {
  return request<DepartmentList>("/pharmacy/departments");
}

export function createDepartment(body: DepartmentPayload) {
  return request<DepartmentOne>("/pharmacy/departments", { method: "POST", body });
}

export function updateDepartment(id: string, body: DepartmentPayload) {
  return request<DepartmentOne>(`/pharmacy/departments/${id}`, { method: "PATCH", body });
}
