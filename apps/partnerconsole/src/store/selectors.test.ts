import { configureStore } from "@reduxjs/toolkit";
import { describe, expect, it } from "vitest";
import { applicationReducer } from "@/store/slices/application/applicationSlice";
import {
  selectApplication,
  selectApplicationSubmit,
} from "@/store/slices/application/applicationSelectors";
import { dashboardReducer } from "@/store/slices/dashboard/dashboardSlice";
import { selectDashboard, selectDashboardSave } from "@/store/slices/dashboard/dashboardSelectors";
import { expensesReducer } from "@/store/slices/expenses/expensesSlice";
import {
  selectExpenseExport,
  selectExpenseSave,
  selectExpenses,
} from "@/store/slices/expenses/expensesSelectors";
import { inventoryReducer } from "@/store/slices/inventory/inventorySlice";
import {
  selectInventory,
  selectInventoryHsn,
  selectInventoryLocation,
  selectInventoryPrice,
  selectInventorySearch,
} from "@/store/slices/inventory/inventorySelectors";
import type { PatientList } from "@/libs/utils/patientsUtils/model";
import { patientsReducer } from "@/store/slices/patients/patientsSlice";
import {
  selectPatientDetail,
  selectPatientExport,
  selectPatientRows,
  selectPatientSave,
  selectPatients,
} from "@/store/slices/patients/patientsSelectors";
import { wardsReducer } from "@/store/slices/wards/wardsSlice";
import { selectAdmissions, selectWardSave, selectWards } from "@/store/slices/wards/wardsSelectors";

describe("slice selectors", () => {
  it("reads each slice of idle state", () => {
    const application = configureStore({ reducer: { application: applicationReducer } });
    expect(selectApplication(application.getState()).status).toBe("idle");
    expect(selectApplicationSubmit(application.getState()).status).toBe("idle");

    const dashboard = configureStore({ reducer: { dashboard: dashboardReducer } });
    expect(selectDashboard(dashboard.getState()).status).toBe("idle");
    expect(selectDashboardSave(dashboard.getState()).status).toBe("idle");

    const expenses = configureStore({ reducer: { expenses: expensesReducer } });
    expect(selectExpenses(expenses.getState()).status).toBe("idle");
    expect(selectExpenseSave(expenses.getState()).status).toBe("idle");
    expect(selectExpenseExport(expenses.getState()).status).toBe("idle");

    const inventory = configureStore({ reducer: { inventory: inventoryReducer } });
    expect(selectInventory(inventory.getState()).status).toBe("idle");
    expect(selectInventorySearch(inventory.getState()).status).toBe("idle");
    expect(selectInventoryLocation(inventory.getState()).status).toBe("idle");
    expect(selectInventoryHsn(inventory.getState()).status).toBe("idle");
    expect(selectInventoryPrice(inventory.getState()).status).toBe("idle");

    const patients = configureStore({ reducer: { patients: patientsReducer } });
    expect(selectPatients(patients.getState()).status).toBe("idle");
    expect(selectPatientRows(patients.getState())).toEqual([]);
    expect(selectPatientDetail(patients.getState()).status).toBe("idle");
    expect(selectPatientSave(patients.getState()).status).toBe("idle");
    expect(selectPatientExport(patients.getState()).status).toBe("idle");
    expect(
      selectPatientRows({
        patients: {
          ...patients.getState().patients,
          list: {
            ...patients.getState().patients.list,
            data: { patients: [] } as unknown as PatientList,
          },
        },
      }),
    ).toEqual([]);

    const wards = configureStore({ reducer: { wards: wardsReducer } });
    expect(selectWards(wards.getState()).status).toBe("idle");
    expect(selectAdmissions(wards.getState()).status).toBe("idle");
    expect(selectWardSave(wards.getState()).status).toBe("idle");
  });
});
