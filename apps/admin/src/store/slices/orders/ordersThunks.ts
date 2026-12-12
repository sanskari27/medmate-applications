import type { OrderListQuery } from "@/libs/types/orders";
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
export const readOrderPrescriptionFile = loadThunk(
  "orders/readPrescriptionFile",
  (id: string) => ordersService.readPrescriptionFile(id),
  "Could not open this file",
);
export const readParcelPhoto = loadThunk(
  "orders/readParcelPhoto",
  (id: string) => ordersService.readParcelPhoto(id),
  "Could not open the sealed parcel photo",
);
