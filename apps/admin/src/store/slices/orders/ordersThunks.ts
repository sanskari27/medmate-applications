import { createAsyncThunk } from "@reduxjs/toolkit";
import type { CodedReason } from "@/libs/types/approvals";
import type { OrderAction, OrderListQuery } from "@/libs/types/orders";
import { problemMessage } from "@/libs/utils/problemMessage";
import { ordersService } from "@/services/orders";
import { loadThunk } from "@/store/loadThunk";
import { reloadRecord } from "@/store/reloadRecord";
import { selectOrder } from "./ordersSelectors";

export const fetchOrders = loadThunk(
  "orders/fetchOrders",
  (query: OrderListQuery) => ordersService.listOrders(query),
  "Could not load orders",
);
export const fetchOrder = loadThunk(
  "orders/fetchOrder",
  (id: string) => ordersService.orderDetail(id),
  "Could not load this order",
);
export const runOrderAction = createAsyncThunk(
  "orders/runAction",
  async (arg: { id: string; action: OrderAction; reason: CodedReason }, api) => {
    try {
      const saved =
        arg.action === "cancel"
          ? await ordersService.cancelOrder(arg.id, arg.reason)
          : arg.action === "reassign"
            ? await ordersService.reassignOrder(arg.id, arg.reason.note)
            : await ordersService.newDeliveryCode(arg.id);
      await api.dispatch(reloadRecord(fetchOrder, selectOrder, arg.id));
      return saved;
    } catch (error) {
      return api.rejectWithValue(problemMessage(error, "Could not update this order"));
    }
  },
);
export const readOrderPrescriptionFile = loadThunk(
  "orders/readPrescriptionFile",
  (arg: { id: string; page: number }) => ordersService.readPrescriptionFile(arg.id, arg.page),
  "Could not open this file",
);
export const readParcelPhoto = loadThunk(
  "orders/readParcelPhoto",
  (id: string) => ordersService.readParcelPhoto(id),
  "Could not open the sealed parcel photo",
);
