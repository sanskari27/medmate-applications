import type { EmployeesState } from "./employeesSlice";

export const selectEmployees = (state: { employees: EmployeesState }) => state.employees.list;
export const selectEmployeesSave = (state: { employees: EmployeesState }) => state.employees.save;
