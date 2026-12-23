import { AmountInput, amountShakeClass, Box, Button, cn, Stack, Text } from "@medmate/ui";
import { locationLabel, type InventoryProduct } from "@/libs/utils/inventoryUtils/model";
import type { Offer } from "@/libs/utils/offersUtils/model";
import type { KeyboardEvent } from "react";
import {
  hospitalRate,
  purchaseLine,
  sellableBatches,
  type CartLine,
  type DiscountKind,
  type RateKind,
  type StockWarning,
} from "@/libs/utils/billingUtils/model";
import { batchLabel, lineFigures, rupee } from "../../billingView";

/** Compact cell control — still uses shared border/focus tokens. */
export const smallCell =
  "h-8 w-full rounded-sm border border-line-2 bg-paper px-2 text-13 text-ink outline-none focus:border-mid focus:shadow-focus";

const stickyCell = "sticky z-20 bg-canvas";
const leftEdge = "shadow-[1px_0_0_var(--color-line)]";
const rightEdge = "shadow-[-1px_0_0_var(--color-line)]";
const headCell = "border-b border-line px-3 py-2 font-bold whitespace-nowrap";
const bodyCell = "px-3 py-2 align-middle";
const moneyCell = `${bodyCell} text-right text-13 leading-4 whitespace-nowrap tabular-nums`;

export function BillingCart({
  lines,
  products,
  offers,
  qtyDraft,
  units,
  loading,
  notice,
  discountFault,
  stock,
  onSplit,
  onChooseBatch,
  onQtyChange,
  onQtyBlur,
  onQtyKey,
  onLooseChange,
  onDiscountType,
  onDiscountValue,
  onRate,
  onRemove,
  cost = false,
  interstate = false,
}: {
  lines: CartLine[];
  products: InventoryProduct[];
  offers: Offer[];
  qtyDraft: Record<string, string>;
  units: number;
  loading: boolean;
  notice: string | null;
  discountFault?: { source: string; tick: number } | null;
  stock: StockWarning | null;
  onSplit: () => void;
  onChooseBatch: (line: CartLine, batchNo: string) => void;
  onQtyChange: (line: CartLine, raw: string) => void;
  onQtyBlur: (key: string) => void;
  onQtyKey: (event: KeyboardEvent<HTMLInputElement>, line: CartLine) => void;
  onLooseChange?: (line: CartLine, raw: string) => void;
  onDiscountType: (line: CartLine, type: DiscountKind) => void;
  onDiscountValue: (line: CartLine, value: number) => void;
  onRate?: (line: CartLine, rate: RateKind) => void;
  onRemove: (key: string) => void;
  cost?: boolean;
  interstate?: boolean;
}) {
  return (
    <Box className="flex min-h-0 flex-1 flex-col overflow-hidden rounded-md border border-line bg-paper shadow-sm">
      <Box className="min-h-0 flex-1 overflow-auto">
        <table
          aria-label="Cart"
          className="w-full min-w-[1160px] border-collapse text-left text-13"
        >
          <thead className="sticky top-0 z-10 bg-canvas text-xs font-bold tracking-wide text-muted uppercase">
            <tr>
              <th className={`${headCell} ${stickyCell} left-0 w-9 min-w-9 ${leftEdge}`}>#</th>
              <th className={`${headCell} ${stickyCell} left-9 min-w-[180px] ${leftEdge}`}>
                Product
              </th>
              <th className={`${headCell} min-w-[280px]`}>Batch</th>
              <th className={headCell}>Qty</th>
              <th className={headCell}>Loose</th>
              <th className={`${headCell} text-right`}>{cost ? "Rate" : "MRP"}</th>
              {cost ? null : <th className={`${headCell} text-right`}>Offer</th>}
              <th className={headCell}>Special</th>
              {(interstate ? ["IGST"] : ["CGST", "SGST"]).map((tax) => (
                <th key={tax} className={`${headCell} text-right`}>
                  {tax}
                </th>
              ))}
              <th className={`${headCell} text-right`}>GST</th>
              <th className={`${headCell} text-right`}>Discount</th>
              <th className={`${headCell} ${stickyCell} right-10 text-right ${rightEdge}`}>
                Amount
              </th>
              <th className={`${headCell} ${stickyCell} right-0 w-10 text-center ${rightEdge}`} />
            </tr>
          </thead>
          <tbody>
            {lines.map((line, index) => {
              const product = products.find((item) => item.productId === line.productId);
              const batches = product ? sellableBatches(product) : [];
              const batch = batches.find((item) => item.batchNo === line.batchNo) ?? null;
              const purchase = purchaseLine(line, cost);
              const view = lineFigures(line, product, batch, offers, purchase ? "cost" : "mrp");
              const name = product?.name ?? line.productId;
              const rack = product ? locationLabel(product) : "—";
              return (
                <tr
                  key={line.key}
                  data-line-key={line.key}
                  className="group border-t border-line align-middle focus-within:bg-wash-2"
                >
                  <td
                    className={`${bodyCell} ${stickyCell} left-0 w-9 min-w-9 text-center text-xs text-muted ${leftEdge}`}
                  >
                    {index + 1}
                  </td>
                  <td className={`${bodyCell} ${stickyCell} left-9 min-w-[180px] ${leftEdge}`}>
                    <Text
                      as="span"
                      className="block text-13 leading-4 font-bold break-words whitespace-normal"
                    >
                      {name}{" "}
                      <Text as="span" className="font-medium text-muted">
                        {line.productId}
                      </Text>
                      {rack !== "—" ? (
                        <>
                          {" "}
                          <Text as="span" className="text-xs font-medium text-muted">
                            {rack}
                          </Text>
                        </>
                      ) : null}
                    </Text>
                  </td>
                  <td className={bodyCell}>
                    <select
                      aria-label={`Batch for ${name}`}
                      data-line-key={line.key}
                      data-col="batch"
                      title={batch ? batchLabel(batch, purchase, product?.sellLoose) : undefined}
                      value={line.batchNo ?? ""}
                      onChange={(event) => onChooseBatch(line, event.target.value)}
                      className={smallCell}
                    >
                      {line.batchNo ? null : <option value="">Choose batch</option>}
                      {batches.map((item) => (
                        <option
                          key={item.batchNo}
                          value={item.batchNo}
                          title={batchLabel(item, purchase, product?.sellLoose)}
                        >
                          {batchLabel(item, purchase, product?.sellLoose)}
                        </option>
                      ))}
                    </select>
                  </td>
                  <td className={bodyCell}>
                    <AmountInput
                      aria-label={`Quantity for ${name}`}
                      data-line-key={line.key}
                      data-col="qty"
                      inputMode="numeric"
                      variant="plain"
                      value={qtyDraft[line.key] ?? (line.qty === 0 ? "" : String(line.qty))}
                      onChange={(event) => onQtyChange(line, event.target.value)}
                      onBlur={() => onQtyBlur(line.key)}
                      onKeyDown={(event) => onQtyKey(event, line)}
                      className={cn(smallCell, "!w-14 text-center font-bold tabular-nums")}
                    />
                  </td>
                  <td className={bodyCell}>
                    {product?.sellLoose ? (
                      <AmountInput
                        aria-label={`Loose for ${name}`}
                        inputMode="numeric"
                        variant="plain"
                        value={line.looseQty ? String(line.looseQty) : ""}
                        onChange={(event) => onLooseChange?.(line, event.target.value)}
                        className={cn(smallCell, "!w-14 text-center font-bold tabular-nums")}
                      />
                    ) : (
                      <span className="text-muted">—</span>
                    )}
                  </td>
                  <td className={cost ? bodyCell : moneyCell}>
                    {cost ? (
                      <Stack direction="row" align="center" gap={1}>
                        <select
                          aria-label={`Rate for ${name}`}
                          data-line-key={line.key}
                          data-col="rate"
                          value={hospitalRate(line)}
                          onChange={(event) => onRate?.(line, event.target.value as RateKind)}
                          className={cn(smallCell, "!w-28")}
                        >
                          <option value="purchase">Purchase Rate</option>
                          <option value="mrp">MRP</option>
                        </select>
                        <span className="text-13 leading-4 whitespace-nowrap tabular-nums">
                          {view ? rupee(view.mrp) : "—"}
                        </span>
                      </Stack>
                    ) : view ? (
                      rupee(view.mrp)
                    ) : (
                      "—"
                    )}
                  </td>
                  {cost ? null : (
                    <td className={`${moneyCell} text-dark`}>
                      {view?.offer ? (
                        <>
                          <span className="block truncate text-xs leading-4 font-bold text-ink">
                            {view.offer.title}
                          </span>
                          <span className="block text-xs leading-4">
                            -{rupee(view.offerDiscount)}
                          </span>
                        </>
                      ) : (
                        <span className="text-muted">—</span>
                      )}
                    </td>
                  )}
                  <td className={bodyCell}>
                    {purchase ? (
                      <span className="text-muted">—</span>
                    ) : (
                      <Stack direction="row" align="center" gap={1}>
                        <select
                          aria-label={`Special discount for ${name}`}
                          data-line-key={line.key}
                          data-col="special"
                          value={line.discountType}
                          onChange={(event) =>
                            onDiscountType(line, event.target.value as DiscountKind)
                          }
                          aria-invalid={discountFault?.source === line.key || undefined}
                          className={cn(
                            smallCell,
                            "!w-20",
                            amountShakeClass(
                              discountFault?.source === line.key ? discountFault.tick : false,
                            ),
                          )}
                        >
                          <option value="none">None</option>
                          <option value="percent">%</option>
                          <option value="flat">₹</option>
                        </select>
                        <AmountInput
                          aria-label={`Special value for ${name}`}
                          data-line-key={line.key}
                          data-col="special-value"
                          variant="plain"
                          value={line.discountValue}
                          onChange={(event) => onDiscountValue(line, Number(event.target.value))}
                          shakeOnError={
                            discountFault?.source === line.key ? discountFault.tick : false
                          }
                          className={cn(smallCell, "!w-14 tabular-nums")}
                          disabled={line.discountType === "none"}
                        />
                      </Stack>
                    )}
                  </td>
                  {(interstate ? (["gst"] as const) : (["cgst", "sgst"] as const)).map((tax) => (
                    <td key={tax} className={moneyCell}>
                      {view ? rupee(view[tax]) : "—"}
                    </td>
                  ))}
                  <td className={moneyCell} title={view ? `GST ${view.rate}% included` : undefined}>
                    {view ? (
                      <>
                        <span className="block leading-4">{rupee(view.gst)}</span>
                        <span className="block text-xs leading-4 text-muted">{view.rate}%</span>
                      </>
                    ) : (
                      "—"
                    )}
                  </td>
                  <td className={`${moneyCell} text-dark`}>
                    {view && view.discount > 0 ? `-${rupee(view.discount)}` : "—"}
                  </td>
                  <td
                    className={`${moneyCell} ${stickyCell} right-10 font-bold text-ink ${rightEdge}`}
                  >
                    {view ? rupee(view.net) : "—"}
                  </td>
                  <td className={`px-1 py-2 text-center ${stickyCell} right-0 w-10 ${rightEdge}`}>
                    <Button
                      type="button"
                      variant="ghost"
                      size="sm"
                      aria-label={`Remove ${name}`}
                      data-line-key={line.key}
                      data-col="delete"
                      title="Remove row (Alt+Backspace)"
                      className="h-8 w-8 px-0 text-base leading-none text-muted hover:bg-rose-bg hover:text-rose"
                      onClick={() => onRemove(line.key)}
                    >
                      ×
                    </Button>
                  </td>
                </tr>
              );
            })}
          </tbody>
        </table>
        {lines.length === 0 ? (
          <Box className="px-3 py-10 text-center">
            <Text as="span" className="block text-sm font-semibold">
              No items in this bill
            </Text>
            <Text as="span" className="mt-1 block text-13 text-muted">
              Type in search and press Enter. F3 jumps back to search.
            </Text>
          </Box>
        ) : null}
      </Box>
      <Box className="flex shrink-0 items-center justify-between gap-3 border-t border-line bg-canvas px-3 py-2 text-xs text-muted">
        <Text as="span" className="text-xs tabular-nums">
          Rows {lines.length} · Units {units}
          {loading ? " · Loading stock…" : ""}
        </Text>
        <Text as="span" className="hidden text-xs text-faint sm:inline">
          Scroll sideways for tax columns →
        </Text>
        <Text
          as="span"
          role="status"
          className={`inline-flex items-center gap-2 text-xs ${stock || notice ? "text-rose" : "text-dark"}`}
        >
          {stock ? (
            <>
              {stock.message}
              {stock.lines ? (
                <Button type="button" variant="line" size="sm" onClick={onSplit}>
                  Split
                </Button>
              ) : null}
              {notice ? <span>· {notice}</span> : null}
            </>
          ) : (
            (notice ?? "F3 search · Tab next cell · +/− quantity")
          )}
        </Text>
      </Box>
    </Box>
  );
}
