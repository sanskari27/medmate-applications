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
    total: String(body.board.total),
    approved: String(body.board.approved),
    pendingCompliance: String(body.board.pendingCompliance),
    pendingAdmin: String(body.board.pendingAdmin),
    rejected: String(body.board.rejected),
    other: String(body.board.other),
    daysToSubmit: span(body.board.daysToSubmit, "days"),
    openSupport: String(body.board.openSupport),
    dormant: String(body.board.dormant),
    onlineOrders: `${body.board.onlineOrders} of ${body.board.total}`,
    kiosk: `${body.board.kiosk} of ${body.board.total}`,
    eInvoicing: `${body.board.eInvoicing} of ${body.board.total}`,
    looseSelling: `${body.board.looseSelling} of ${body.board.total}`,
    lowStockAlerts: `${body.board.lowStockAlerts} of ${body.board.total}`,
    body,
  };
});
