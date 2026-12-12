import type { OrderPrescriptionsState } from "./orderPrescriptionsTypes";

type Tree = { orderPrescriptions: OrderPrescriptionsState };

export const selectOrderPrescriptions = (state: Tree) => state.orderPrescriptions.list;
export const selectOrderPrescription = (state: Tree) => state.orderPrescriptions.detail;
export const selectOrderPrescriptionDecision = (state: Tree) => state.orderPrescriptions.decide;
