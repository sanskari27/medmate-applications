import type { DepartmentsState } from "./departmentsSlice";

export const selectDepartments = (state: { departments: DepartmentsState }) =>
  state.departments.list;
export const selectDepartmentsSave = (state: { departments: DepartmentsState }) =>
  state.departments.save;
