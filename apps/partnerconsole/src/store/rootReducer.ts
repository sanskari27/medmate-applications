import { combineReducers } from "@reduxjs/toolkit";
import { applicationReducer } from "./slices/application/applicationSlice";
import { authReducer } from "./slices/auth/authSlice";
import { billingReducer } from "./slices/billing/billingSlice";
import { dashboardReducer } from "./slices/dashboard/dashboardSlice";
import { departmentsReducer } from "./slices/departments/departmentsSlice";
import { distributorsReducer } from "./slices/distributors/distributorsSlice";
import { doctorsReducer } from "./slices/doctors/doctorsSlice";
import { employeesReducer } from "./slices/employees/employeesSlice";
import { expensesReducer } from "./slices/expenses/expensesSlice";
import { inventoryReducer } from "./slices/inventory/inventorySlice";
import { invoiceSettingsReducer } from "./slices/invoiceSettings/invoiceSettingsSlice";
import { offersReducer } from "./slices/offers/offersSlice";
import { onlineOrdersReducer } from "./slices/onlineOrders/onlineOrdersSlice";
import { patientsReducer } from "./slices/patients/patientsSlice";
import { profileReducer } from "./slices/profile/profileSlice";
import { purchasesReducer } from "./slices/purchases/purchasesSlice";
import { racksReducer } from "./slices/racks/racksSlice";
import { reportsReducer } from "./slices/reports/reportsSlice";
import { salesReducer } from "./slices/sales/salesSlice";
import { supportReducer } from "./slices/support/supportSlice";
import { usersReducer } from "./slices/users/usersSlice";
import { wardsReducer } from "./slices/wards/wardsSlice";

export const rootReducer = combineReducers({
  auth: authReducer,
  application: applicationReducer,
  profile: profileReducer,
  billing: billingReducer,
  support: supportReducer,
  users: usersReducer,
  employees: employeesReducer,
  doctors: doctorsReducer,
  departments: departmentsReducer,
  wards: wardsReducer,
  distributors: distributorsReducer,
  purchases: purchasesReducer,
  inventory: inventoryReducer,
  racks: racksReducer,
  offers: offersReducer,
  invoiceSettings: invoiceSettingsReducer,
  sales: salesReducer,
  patients: patientsReducer,
  expenses: expensesReducer,
  onlineOrders: onlineOrdersReducer,
  reports: reportsReducer,
  dashboard: dashboardReducer,
});
