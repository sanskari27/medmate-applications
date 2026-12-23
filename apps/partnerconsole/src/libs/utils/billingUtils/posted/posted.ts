export type PostedLine = {
  productId: string;
  name: string;
  composition: string | null;
  batchNo: string;
  expiry: string;
  qty: number;
  mrp: string;
  unitPrice: string;
  gst: number;
  hsn?: string | null;
  offerId: string | null;
  offerTitle: string | null;
  discount: string;
  looseQty?: number;
  looseUnitPrice?: string | null;
};

export type PostedBill = {
  number: string;
  patientName: string;
  patientPhone: string;
  prescribedBy: string | null;
  prescriptionNumber: string | null;
  tender: string;
  billedBy?: string | null;
  buyerGstin?: string | null;
  interstate?: boolean;
  soldAt: string;
  subtotal: string;
  discount: string;
  payable: string;
  extraType?: string;
  extraValue?: string;
  extraAmount?: string;
  lines: PostedLine[];
};
