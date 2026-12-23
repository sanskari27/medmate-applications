import { createAsyncThunk } from "@reduxjs/toolkit";
import type { PayoutFilters, PayoutQuery } from "@/libs/types/payouts";
import type { OwnerSummary } from "@/libs/types/pharmacy";
import { problemMessage } from "@/libs/utils/problemMessage";
import { payoutsService } from "@/services/payouts";
import { pharmaciesService, type OwnerPage } from "@/services/pharmacies";
import { loadThunk } from "@/store/loadThunk";
import type { PayoutsState } from "./payoutsTypes";

const SHOPS_PER_PAGE = 100;

export const fetchPayouts = loadThunk(
  "payouts/fetchPayouts",
  (query: PayoutQuery) => payoutsService.list(query),
  "Could not load payouts",
);

async function everyShop(): Promise<OwnerSummary[]> {
  const shops: OwnerSummary[] = [];
  let pages = 1;
  for (let page = 1; page <= pages; page += 1) {
    // The server always sends a page here. The bare list in OwnerList is an older shape.
    const body = (await pharmaciesService.listOwners({
      page,
      size: SHOPS_PER_PAGE,
    })) as OwnerPage;
    shops.push(...body.owners);
    pages = Math.ceil(body.total / SHOPS_PER_PAGE);
  }
  return shops;
}

export const fetchPayoutShops = loadThunk(
  "payouts/fetchShops",
  (_unused: void) => everyShop(),
  "Pharmacy names could not be loaded",
);

export const exportPayouts = loadThunk(
  "payouts/export",
  (filters: PayoutFilters) => payoutsService.exportCsv(filters),
  "Could not export the payouts",
);

export const payPayouts = createAsyncThunk(
  "payouts/pay",
  async (arg: { ids: string[]; reference: string }, api) => {
    try {
      return await payoutsService.pay(arg.ids, arg.reference);
    } catch (error) {
      return api.rejectWithValue(
        problemMessage(
          error,
          "Could not mark these payouts as paid. Check the list before you try again.",
        ),
      );
    } finally {
      const { listArgs } = (api.getState() as { payouts: PayoutsState }).payouts;
      await api.dispatch(fetchPayouts(listArgs!));
    }
  },
);
