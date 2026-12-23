export type OrderStatus =
  | "PAYMENT_PENDING"
  | "PRESCRIPTION_PENDING"
  | "CONFIRMATION_PENDING"
  | "ASSIGNING_RIDER"
  | "RIDER_ASSIGNED"
  | "RIDER_ARRIVED_PHARMACY"
  | "RIDER_ON_THE_WAY"
  | "RIDER_ARRIVED_CUSTOMER"
  | "DELIVERED"
  | "CANCELLED";

/** STUCK is only a filter. No order has it as a status. */
export type OrderStatusFilter = OrderStatus | "STUCK" | "";

export type PaymentStatus = "NOT_REQUIRED" | "PENDING" | "PAID" | "FAILED" | "REFUNDED";
export type PaymentMethod = "COD" | "CARD" | "UPI";
export type OrderAction = "cancel" | "reassign" | "delivery-code";
export type DeliveryType = "INSTANT" | "STANDARD";
export type PrescriptionFilter = "any" | "required" | "none";
export type OrderSort = "newest" | "oldest" | "payable";

export type OrderListQuery = {
  page: number;
  size: number;
  q?: string;
  status?: OrderStatusFilter;
  paymentStatus?: PaymentStatus | "";
  paymentMethod?: PaymentMethod | "";
  deliveryType?: DeliveryType | "";
  prescription?: PrescriptionFilter;
  from?: string;
  to?: string;
  sort?: OrderSort;
};

export type OrderSummary = {
  id: string;
  status: string;
  statusNote: string | null;
  createdAt: string;
  updatedAt: string;
  customerPhone: string | null;
  customerName: string | null;
  city: string | null;
  pincode: string | null;
  pharmacyNames: string[];
  lineCount: number;
  requiresPrescription: boolean;
  deliveryType: string;
  paymentMethod: string;
  paymentStatus: string;
  couponCode: string | null;
  riderAssigned: boolean;
  merchandise: string;
  discount: string;
  payable: string;
  currency: string;
};

export type OrderListResponse = {
  orders: OrderSummary[];
  page: number;
  size: number;
  total: number;
  counts: Record<string, number>;
};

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

export type OrderPharmacy = {
  pharmacyId: string;
  name: string | null;
  distanceKm: number | null;
  drugLicenceNo: string | null;
  pharmacistName: string | null;
  merchandise: string;
  delivery: string;
  discount: string;
  payable: string;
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

export type OrderEta = {
  distanceKm: number | null;
  minutesLow: number | null;
  minutesHigh: number | null;
};

export type OrderReward = {
  walletBalance: number;
};

export type OrderPayment = {
  provider: string;
  status: string;
  environment: string;
  orderId: string;
  sessionId: string | null;
};

export type OrderDetail = {
  id: string;
  status: string;
  statusNote: string | null;
  riderAccountId: string | null;
  paymentMethod: string;
  deliveryType: string;
  couponCode: string | null;
  prescriptionUploadId: string | null;
  prescriptionFileName: string | null;
  prescriptionContentType: string | null;
  prescriptionPages?: number;
  lines: OrderLine[];
  pharmacies: OrderPharmacy[];
  address: OrderAddress | null;
  deliveryInstructions: string | null;
  eta: OrderEta | null;
  reward: OrderReward | null;
  customer: OrderCustomer | null;
  currency: string;
  merchandise: string;
  delivery: string;
  deliveryFee?: string;
  discount: string;
  taxTotal: string;
  platformFee: string;
  handlingFee: string;
  codFee: string;
  instantFee: string;
  payable: string;
  createdAt: string;
  updatedAt: string;
  events: OrderEvent[];
  payment: OrderPayment | null;
  deliveryOtp: string;
};

export type OrderRider = {
  accountId: string;
  phone: string | null;
  displayName: string | null;
};

export type LinkedBill = {
  pharmacyId: string;
  number: string;
  payable: string;
  soldAt: string;
};

export type ParcelPhoto = {
  fileName: string;
  contentType: string;
};

export type AdminOrderDetail = {
  order: OrderDetail;
  rider: OrderRider | null;
  bills: LinkedBill[];
  parcelPhoto: ParcelPhoto | null;
};
