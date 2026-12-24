import type { PageQuery, Paged } from "../paged";

export type OrderPrescriptionFilter = "pending" | "forwarded" | "rejected" | "all";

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

export type OrderEvent = {
  status: string;
  occurredAt: string;
};

export type StaffOrder = {
  id: string;
  status: string;
  statusNote: string | null;
  paymentMethod: string;
  deliveryType: string;
  couponCode: string | null;
  prescriptionUploadId: string | null;
  prescriptionFileName: string | null;
  prescriptionContentType: string | null;
  prescriptionPages?: number;
  lines: OrderLine[];
  address: OrderAddress | null;
  deliveryInstructions: string | null;
  customer: OrderCustomer | null;
  currency: string;
  merchandise: string;
  delivery: string;
  deliveryFee?: string;
  discount: string;
  payable: string;
  createdAt: string;
  updatedAt: string;
  events: OrderEvent[];
};

export type StaffOrderList = Paged & { orders: StaffOrder[] };

export type OrderPrescriptionQuery = PageQuery & { status: OrderPrescriptionFilter };

export type DecisionBody =
  { decision: "approve"; prescribedBy: string } | { decision: "reject"; reason: string };
