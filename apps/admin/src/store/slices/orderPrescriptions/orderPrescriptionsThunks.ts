import { createAsyncThunk } from "@reduxjs/toolkit";
import { problemMessage } from "@/libs/utils/problemMessage";
import type { DecisionBody, OrderPrescriptionFilter } from "@/libs/types/orderPrescriptions";
import { orderPrescriptionsService } from "@/services/orderPrescriptions";
import { loadThunk } from "@/store/loadThunk";

export const fetchOrderPrescriptions = loadThunk(
  "orderPrescriptions/fetchList",
  (status: OrderPrescriptionFilter) => orderPrescriptionsService.list(status),
  "Could not load order prescriptions",
);

export const fetchOrderPrescription = loadThunk(
  "orderPrescriptions/fetchOne",
  (id: string) => orderPrescriptionsService.detail(id),
  "Could not load this order prescription",
);

export const decideOrderPrescription = createAsyncThunk(
  "orderPrescriptions/decide",
  async (arg: { id: string; body: DecisionBody }, { rejectWithValue }) => {
    try {
      return await orderPrescriptionsService.decide(arg.id, arg.body);
    } catch (error) {
      const fallback =
        arg.body.decision === "approve"
          ? "Could not verify this prescription"
          : "Could not reject this prescription";
      return rejectWithValue(problemMessage(error, fallback));
    }
  },
);

export const readOrderPrescriptionFile = loadThunk(
  "orderPrescriptions/readFile",
  (arg: { id: string; page: number }) => orderPrescriptionsService.readFile(arg.id, arg.page),
  "Could not open this file",
);
