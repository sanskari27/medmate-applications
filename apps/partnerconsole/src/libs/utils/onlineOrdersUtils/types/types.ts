export type OrderLine = {
  pharmacyId: string;
  productId: string;
  name: string;
  image: string | null;
  qty: number;
  unitPrice: string;
  lineTotal: string;
  requiresPrescription: boolean;
};

export type OrderAddress = {
  label: string;
  line1: string;
  line2: string | null;
  landmark: string | null;
  city: string;
  pincode: string;
  receiverName: string;
  receiverPhone: string;
};

export type OrderCustomer = {
  accountId: string;
  phone: string;
  displayName: string | null;
};

export type OnlineOrder = {
  id: string;
  status: string;
  statusNote: string | null;
  paymentMethod: string;
  deliveryType: string;
  lines: OrderLine[];
  address: OrderAddress | null;
  deliveryInstructions: string | null;
  customer: OrderCustomer | null;
  merchandise: string;
  delivery: string;
  discount: string;
  payable: string;
  createdAt: string;
  updatedAt: string;
};

export type OnlineOrderList = {
  orders: OnlineOrder[];
};

export type DecisionBody = { decision: "accept" } | { decision: "reject"; reason: string };
