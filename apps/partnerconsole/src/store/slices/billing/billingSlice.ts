import { createSlice, type PayloadAction } from "@reduxjs/toolkit";
import type { CartLine, DiscountKind } from "@/libs/utils/billingUtils/model";
import type { PostedBill } from "@/libs/utils/billingUtils/posted";
import { idle, type AsyncState } from "@/libs/types/asyncState";
import { bindBilling } from "./billingThunks";

export type BillingState = {
  lines: CartLine[];
  patientName: string;
  patientPhone: string;
  walkIn: boolean;
  prescribedBy: string;
  prescriptionNumber: string;
  discountType: DiscountKind;
  discountValue: number;
  // Sent as the idempotency key. Set by the first charge and reused until this draft ends.
  draftKey: string | null;
  posted: PostedBill | null;
  error: string | null;
  posting: AsyncState<null>;
};

export const initialBillingState: BillingState = {
  lines: [],
  patientName: "",
  patientPhone: "",
  walkIn: false,
  prescribedBy: "",
  prescriptionNumber: "",
  discountType: "none",
  discountValue: 0,
  draftKey: null,
  posted: null,
  error: null,
  posting: idle(),
};

const billingSlice = createSlice({
  name: "billing",
  initialState: initialBillingState,
  reducers: {
    linesReplaced(state, action: PayloadAction<CartLine[]>) {
      state.lines = action.payload;
      if (action.payload.length === 0) state.draftKey = null;
      state.error = null;
    },
    patientSet(state, action: PayloadAction<{ name: string; phone: string }>) {
      state.patientName = action.payload.name;
      state.patientPhone = action.payload.phone;
      state.walkIn = false;
    },
    walkInSet(state, action: PayloadAction<boolean>) {
      state.walkIn = action.payload;
      if (action.payload) {
        state.patientName = "";
        state.patientPhone = "";
      }
    },
    prescriptionSet(state, action: PayloadAction<{ doctor: string; number: string }>) {
      state.prescribedBy = action.payload.doctor;
      state.prescriptionNumber = action.payload.number;
    },
    discountSet(state, action: PayloadAction<{ type: DiscountKind; value: number }>) {
      state.discountType = action.payload.type;
      state.discountValue = action.payload.value;
    },
    billPosted(state, action: PayloadAction<PostedBill>) {
      state.posted = action.payload;
      state.lines = [];
      state.error = null;
    },
    billFailed(state, action: PayloadAction<string>) {
      state.error = action.payload;
    },
    saleCleared(state) {
      state.lines = [];
      state.patientName = "";
      state.patientPhone = "";
      state.walkIn = false;
      state.prescribedBy = "";
      state.prescriptionNumber = "";
      state.discountType = "none";
      state.discountValue = 0;
      state.draftKey = null;
      state.posted = null;
      state.error = null;
    },
  },
  extraReducers: (builder) => bindBilling(builder),
});

export const {
  linesReplaced,
  patientSet,
  walkInSet,
  prescriptionSet,
  discountSet,
  billPosted,
  billFailed,
  saleCleared,
} = billingSlice.actions;

export const billingReducer = billingSlice.reducer;
