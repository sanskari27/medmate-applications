export type CashHolding = {
  accountId: string;
  name: string | null;
  phone: string | null;
  held: string;
};

export type CashDeposit = { accountId: string; amount: string; held: string };

export type Cashout = {
  id: string;
  accountId: string;
  name: string | null;
  amount: string;
  status: string;
  payoutKind: string;
  accountHolder: string | null;
  accountNumber: string | null;
  ifsc: string | null;
  upiId: string | null;
  createdAt: string;
};

export type CashoutDecision = "paid" | "rejected";

export type CashoutResult = { id: string; amount: string; status: string };
