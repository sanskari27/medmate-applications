import { createAsyncThunk, type ActionReducerMapBuilder } from "@reduxjs/toolkit";
import type { PostedBill } from "@/libs/utils/billingUtils/posted";
import { beginTask, fail, rejectedText, succeedTask } from "@/libs/types/asyncState";
import { problemMessage } from "@/libs/utils/problemMessage";
import { createBill, type BillPayload } from "@/services/billing";
import { createHospitalBill } from "@/services/hospitals";
import { loadInventory } from "@/store/slices/inventory/inventoryThunks";
import type { InventoryState } from "@/store/slices/inventory/inventorySlice";
import type { BillingState } from "./billingSlice";

export const postBill = createAsyncThunk<
  { bill: PostedBill },
  BillPayload & { hospitalId?: string },
  { rejectValue: string }
>("billing/post", async (body, thunkApi) => {
  try {
    const { hospitalId, ...bill } = body;
    const key = (thunkApi.getState() as unknown as { billing: BillingState }).billing.draftKey!;
    const saved = hospitalId
      ? await createHospitalBill(hospitalId, bill, key)
      : await createBill(bill, key);
    const query = (thunkApi.getState() as unknown as { inventory?: InventoryState }).inventory
      ?.listQuery;
    if (query) void thunkApi.dispatch(loadInventory(query));
    return saved;
  } catch (error) {
    return thunkApi.rejectWithValue(
      problemMessage(error, "Could not post this bill"),
    ) as unknown as {
      bill: PostedBill;
    };
  }
});

export function bindBilling(builder: ActionReducerMapBuilder<BillingState>) {
  builder
    .addCase(postBill.pending, (state, action) => {
      state.draftKey ??= action.meta.requestId;
      beginTask(state.posting);
    })
    .addCase(postBill.fulfilled, (state) => {
      state.draftKey = null;
      succeedTask(state.posting);
    })
    .addCase(postBill.rejected, (state, action) => {
      fail(state.posting, rejectedText(action.payload, "Could not post this bill"));
    });
}
