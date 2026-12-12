import type { EmployeeList, EmployeeOne, EmployeePayload } from "@/libs/utils/employeesUtils/model";
import { request } from "@/services/http";

export function listEmployees() {
  return request<EmployeeList>("/pharmacy/employees");
}

export function createEmployee(body: EmployeePayload | FormData) {
  return request<EmployeeOne>("/pharmacy/employees", { method: "POST", body });
}

export function updateEmployee(
  code: string,
  body: EmployeePayload | FormData | { status: "inactive" },
) {
  return request<EmployeeOne>(`/pharmacy/employees/${code}`, { method: "PATCH", body });
}

export function readEmployeeImage(path: string, signal?: AbortSignal) {
  return request<Blob>(path, { responseType: "blob", signal });
}
