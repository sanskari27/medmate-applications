import type { DataTableColumn } from "@medmate/ui";
import type { Parts } from "@/libs/types/payouts";
import { money } from "@/libs/utils/orders/model";
import { less } from "@/libs/utils/payouts/model";

/** From the goods to the amount. Each number has the sign that it has in the sum of the row. */
export function partsColumns<Row>(
  partsOf: (row: Row) => Parts,
  amount = "Amount",
): DataTableColumn<Row>[] {
  const columns: [keyof Parts, string, (value: string) => string][] = [
    ["goods", "Goods", money],
    ["discount", "Discount", less],
    ["returned", "Returned", less],
    ["commission", "Commission", less],
    ["correction", "Corrections", money],
    ["amount", amount, money],
  ];
  return columns.map(([key, header, write]) => ({
    key,
    header,
    align: "right",
    cellClassName: `whitespace-nowrap tabular-nums ${key === "amount" ? "font-semibold text-ink" : ""}`,
    render: (row) => write(partsOf(row)[key]),
  }));
}
