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

export type OrderRider = {
  accountId: string;
  phone: string | null;
  displayName: string | null;
};

export type OnlineOrder = {
  id: string;
  status: string;
  statusNote: string | null;
  paymentMethod: string;
  paymentStatus?: string | null;
  deliveryType: string;
  prescriptionUploadId?: string | null;
  prescriptionFileName?: string | null;
  prescriptionPages?: number;
  deliveryInstructions?: string | null;
  taxTotal?: string | null;
  lines: OrderLine[];
  address: OrderAddress | null;
  rider?: OrderRider | null;
  merchandise: string;
  deliveryFee: string;
  discount: string;
  payable: string;
  createdAt: string;
  updatedAt: string;
};

export type DecisionBody = { decision: "accept" } | { decision: "reject"; reason: string };
