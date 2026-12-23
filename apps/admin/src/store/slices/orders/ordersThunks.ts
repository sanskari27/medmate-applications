import type { OrderAction, OrderListQuery } from "@/libs/types/orders";
import { ordersService } from "@/services/orders";
import { loadThunk } from "@/store/loadThunk";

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
export const runOrderAction = loadThunk(
  "orders/runAction",
  (arg: { id: string; action: OrderAction; reason: string }) => {
    if (arg.action === "cancel") return ordersService.cancelOrder(arg.id, arg.reason);
    if (arg.action === "reassign") return ordersService.reassignOrder(arg.id, arg.reason);
    return ordersService.newDeliveryCode(arg.id);
  },
  "Could not update this order",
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
