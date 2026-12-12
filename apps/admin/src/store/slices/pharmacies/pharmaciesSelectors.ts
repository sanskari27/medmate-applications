import { createSelector } from "@reduxjs/toolkit";
import type { PharmaciesState } from "./pharmaciesTypes";

type Tree = { pharmacies: PharmaciesState };

export const selectPharmacyList = (state: Tree) => state.pharmacies.list;
export const selectPharmacyDetail = (state: Tree) => state.pharmacies.detail;
export const selectPharmacyFleet = (state: Tree) => state.pharmacies.fleet;
export const selectPharmacyInsights = (state: Tree) => state.pharmacies.insights;
export const selectPharmacyBlock = (state: Tree) => state.pharmacies.block;

function span(value: string | null, unit: string): string {
  return value ? `${value} ${unit}` : "—";
}

export const selectFleetStats = createSelector(selectPharmacyFleet, (fleet) => {
  const body = fleet.data;
  if (!body) return null;
  return {
    total: String(body.total),
    approved: String(body.status.approved),
    blocked: String(body.status.blocked),
    complianceReview: String(body.status.complianceReview),
    finalReview: String(body.status.finalReview),
    incomplete: String(body.status.incomplete),
    rejected: String(body.status.rejected),
    daysToSubmit: span(body.timing.daysToSubmit, "days"),
    daysToDecision: span(body.timing.daysToDecision, "days"),
    openSupport: String(body.support.open),
    medianResolve: span(body.support.medianResolveHours, "hours"),
    onlineOrders: `${body.features.onlineOrders} of ${body.features.pharmacies}`,
    kiosk: `${body.features.kiosk} of ${body.features.pharmacies}`,
    eInvoicing: `${body.features.eInvoicing} of ${body.features.pharmacies}`,
    looseSelling: `${body.features.looseSelling} of ${body.features.pharmacies}`,
    lowStockAlerts: `${body.features.lowStockAlerts} of ${body.features.pharmacies}`,
    body,
  };
});
