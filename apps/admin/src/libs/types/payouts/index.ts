export type PayoutStatus = "due" | "paid";

export type Payout = {
  id: string;
  orderId: string;
  pharmacyId: string;
  pharmacy: string;
  deliveredAt: string;
  gross: string;
  returned: string;
  commission: string;
  net: string;
  status: PayoutStatus;
  paidAt: string | null;
  reference: string | null;
};

export type PayoutFilters = {
  pharmacyId: string;
  status: PayoutStatus | "";
  from: string;
  to: string;
};

export type PayoutQuery = PayoutFilters & { page: number; size: number };

export type PayoutPage = {
  payouts: Payout[];
  due: string;
  page: number;
  size: number;
  total: number;
};

export type PaidPayouts = { count: number; total: string };
