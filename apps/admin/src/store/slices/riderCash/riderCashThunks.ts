import type { CashoutQuery, CashQuery, StatementDay } from "@/libs/types/riderCash";
import { riderCashService } from "@/services/riderCash";
import { loadThunk } from "@/store/loadThunk";

export const ENTRIES = 25;

export const fetchCashHeld = loadThunk(
  "riderCash/fetchHeld",
  (query: CashQuery) => riderCashService.held(query),
  "Could not load the cash riders hold",
);

/** The key is "rider/page", one text for `reloadRecord`. */
export const fetchCashAccount = loadThunk(
  "riderCash/fetchAccount",
  (key: string) => {
    const [accountId, page] = key.split("/") as [string, string];
    return riderCashService.account(accountId, { page: Number(page), size: ENTRIES });
  },
  "Could not open the cash of this rider",
);

export const fetchRiderStatement = loadThunk(
  "riderCash/fetchStatement",
  (query: StatementDay) => riderCashService.statement(query),
  "Could not load the statement",
);

export const fetchCashouts = loadThunk(
  "riderCash/fetchCashouts",
  (query: CashoutQuery) => riderCashService.cashouts(query),
  "Could not load cash-outs",
);

export const fetchCashout = loadThunk(
  "riderCash/fetchCashout",
  (id: string) => riderCashService.cashout(id),
  "Could not open this cash-out",
);
