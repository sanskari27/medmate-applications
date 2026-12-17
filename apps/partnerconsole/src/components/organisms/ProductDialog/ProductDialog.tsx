import { useEffect, useMemo, useState, type ReactNode } from "react";
import { useNavigate } from "react-router-dom";
import { Box, Button, Heading, Input, Stack, Text } from "@medmate/ui";
import { PageBar } from "@/components/molecules/PageBar";
import { cn } from "@/libs/utils/className";
import { asyncView } from "@/libs/types/asyncState";
import { problemMessage } from "@/libs/utils/problemMessage";
import { useAuthState } from "@/store/slices/auth";
import { useAppDispatch, useAppSelector } from "@/store/hooks";
import {
  clearPrice,
  saveHsn,
  saveLocation,
  saveOnlinePrice,
  selectInventoryHsn,
  selectInventoryLocation,
  selectInventoryPrice,
} from "@/store/slices/inventory";
import { loadPurchases, selectPurchases } from "@/store/slices/purchases";
import {
  batchStock,
  cost,
  expiryLabel,
  expiryTone,
  inventoryAccess,
  hsnProblem,
  inr,
  isLow,
  isOut,
  locationLabel,
  nearestExpiry,
  onlineAmounts,
  onlinePriceProblem,
  retail,
  units,
  type ExpiryTone,
  type InventoryProduct,
} from "@/libs/utils/inventoryUtils/model";

const headCell =
  "sticky top-0 z-[1] border-b border-line bg-wash-2 px-3.5 py-[11px] text-left text-xs font-bold tracking-[0.07em] whitespace-nowrap text-muted uppercase";
const bodyCell = "border-b border-line px-3.5 py-[11px] align-middle text-[13px] text-ink-2";
const footCell =
  "border-t-2 border-line-2 bg-wash-2 px-3.5 py-[11px] text-[13px] font-extrabold text-ink-2";
const sectionLabel = "mb-2 text-[11px] font-extrabold tracking-[0.08em] text-faint uppercase";
const pillTone: Record<ExpiryTone, string> = {
  rose: "bg-rose-bg text-rose",
  gold: "bg-amber-bg text-gold-d",
  gray: "bg-gray-pill text-muted",
};

export function ProductDialog({
  product,
  onClose,
  onLocationSaved,
}: {
  product: InventoryProduct | null;
  onClose: () => void;
  onLocationSaved?: () => void;
}) {
  const navigate = useNavigate();
  const { session } = useAuthState();
  const canPlace =
    session?.account.pharmacyRole === "owner" ||
    (session?.account.permissions ?? []).includes("racks:update");
  const canPrice = inventoryAccess(
    session?.account.pharmacyRole,
    session?.account.permissions,
  ).update;
  const [tab, setTab] = useState<"details" | "batches">("details");
  const [historyPage, setHistoryPage] = useState(1);
  const [rack, setRack] = useState(product?.rack ?? "");
  const [alt, setAlt] = useState(product?.rackAlt ?? "");
  const [onlineMrp, setOnlineMrp] = useState(product?.onlineMrp ?? "");
  const [onlinePrice, setOnlinePrice] = useState(product?.onlinePrice ?? "");
  const [priceTouched, setPriceTouched] = useState(false);
  const [hsn, setHsnCode] = useState(product?.hsn ?? "");
  const [hsnTouched, setHsnTouched] = useState(false);
  const dispatch = useAppDispatch();
  const locationState = asyncView(useAppSelector(selectInventoryLocation));
  const hsnState = asyncView(useAppSelector(selectInventoryHsn));
  const onlineState = asyncView(useAppSelector(selectInventoryPrice));
  const clearState = onlineState;
  const history = asyncView(useAppSelector(selectPurchases));
  useEffect(() => {
    if (!product || tab !== "batches") return;
    void dispatch(loadPurchases({ productId: product.productId, page: historyPage, size: 25 }));
  }, [dispatch, historyPage, product, tab]);
  const batches = useMemo(
    () => (product?.batches ?? []).filter((batch) => batch.qty > 0 || (batch.looseQty ?? 0) > 0),
    [product],
  );
  useEffect(() => {
    setRack(product?.rack ?? "");
    setAlt(product?.rackAlt ?? "");
    setOnlineMrp(product?.onlineMrp ?? "");
    setOnlinePrice(product?.onlinePrice ?? "");
    setPriceTouched(false);
    setHsnCode(product?.hsn ?? "");
    setHsnTouched(false);
    setHistoryPage(1);
  }, [product]);
  if (!product) return null;
  const priceProblem = onlinePriceProblem(onlineMrp, onlinePrice);
  const priceError = priceTouched ? priceProblem : null;
  const hsnError = hsnTouched ? hsnProblem(hsn) : null;
  const hsnDirty = hsn.trim() !== (product.hsn ?? "");
  const listed = Boolean(product.onlineMrp && product.onlinePrice);
  const stock = units(product);
  const purchases = history.data?.purchases ?? [];
  const expiry = nearestExpiry(product);
  const dirty =
    rack.trim().toUpperCase() !== (product.rack ?? "").trim().toUpperCase() ||
    alt.trim().toUpperCase() !== (product.rackAlt ?? "").trim().toUpperCase();
  const detailRows: { label: string; value: ReactNode }[] = [
    { label: "Marketer", value: product.marketer ?? "—" },
    { label: "Composition", value: product.composition ?? "—" },
    { label: "Form", value: product.form ?? "—" },
    { label: "Pack", value: product.pack ?? "—" },
    { label: "Type", value: product.type ?? "—" },
    { label: "Stock", value: String(stock) },
    { label: "Cost value", value: inr(cost(product)) },
    { label: "Retail value", value: inr(retail(product)) },
    { label: "Nearest expiry", value: expiry ? <ExpiryPill expiry={expiry} /> : "—" },
  ];
  return (
    <Box
      className="fixed inset-0 z-40 flex items-center justify-center bg-[rgba(13,32,21,0.5)] p-6 backdrop-blur-[3px]"
      onClick={onClose}
    >
      <Box
        role="dialog"
        aria-modal="true"
        aria-label={product.name}
        className="flex max-h-[90vh] w-full max-w-[720px] flex-col overflow-hidden rounded-lg bg-paper shadow-pop"
        onClick={(event) => event.stopPropagation()}
      >
        <Stack
          direction="row"
          align="center"
          justify="between"
          gap={3}
          className="border-b border-line px-5 py-4"
        >
          <Box className="min-w-0">
            <Heading level={3} className="text-[17px]">
              {product.name}
            </Heading>
            {isOut(product) || isLow(product) ? (
              <Text className="mt-1  flex w-fit rounded-full bg-rose-bg px-[9px] py-[3px] text-[11px] font-bold text-rose">
                {isOut(product) ? "Out of stock — reorder now" : "Low stock — at or under reorder"}
              </Text>
            ) : null}
          </Box>
          <Button type="button" variant="ghost" size="sm" aria-label="Close" onClick={onClose}>
            ×
          </Button>
        </Stack>
        <Box className="overflow-y-auto px-5 py-5">
          <Box className="mb-4 inline-flex gap-1 rounded-sm border border-line bg-wash-2 p-0.5">
            <Button
              type="button"
              size="sm"
              variant={tab === "details" ? "primary" : "ghost"}
              className={tab === "details" ? undefined : "border-transparent bg-transparent"}
              onClick={() => setTab("details")}
            >
              Details
            </Button>
            <Button
              type="button"
              size="sm"
              variant={tab === "batches" ? "primary" : "ghost"}
              className={tab === "batches" ? undefined : "border-transparent bg-transparent"}
              onClick={() => setTab("batches")}
            >
              Batches
            </Button>
          </Box>
          {tab === "details" ? (
            <Box>
              <Text className={sectionLabel}>Product details</Text>
              <DataTable headings={["Detail", "Value"]} alignRight={[false, false]}>
                {detailRows.map(({ label, value }) => (
                  <tr key={label} className="transition-colors duration-100 hover:bg-wash-2">
                    <td className={cn(bodyCell, "w-[180px] font-semibold text-muted")}>{label}</td>
                    <td className={cn(bodyCell, "font-semibold text-ink")}>{value}</td>
                  </tr>
                ))}
                <tr className="transition-colors duration-100 hover:bg-wash-2">
                  <td className={cn(bodyCell, "w-[180px] font-semibold text-muted")}>HSN</td>
                  <td className={cn(bodyCell, "font-semibold text-ink")}>
                    {canPrice ? (
                      <Box className="flex flex-wrap items-center gap-2">
                        <Input
                          aria-label="HSN"
                          inputMode="numeric"
                          value={hsn}
                          onChange={(event) => setHsnCode(event.target.value)}
                          onBlur={() => setHsnTouched(true)}
                          placeholder="30049011"
                          className="w-[132px] font-mono"
                        />
                        <Button
                          type="button"
                          size="md"
                          disabled={!hsnDirty || hsnProblem(hsn) !== null || hsnState.isLoading}
                          onClick={() => {
                            setHsnTouched(true);
                            if (hsnProblem(hsn)) return;
                            void dispatch(
                              saveHsn({ productId: product.productId, hsn: hsn.trim() }),
                            ).catch(() => undefined);
                          }}
                        >
                          Save HSN
                        </Button>
                        {hsnError ? (
                          <Text role="alert" className="text-[12.5px] text-rose">
                            {hsnError}
                          </Text>
                        ) : null}
                        {hsnState.isError ? (
                          <Text className="text-[12.5px] text-rose">
                            {problemMessage(hsnState.error, "Could not save the HSN")}
                          </Text>
                        ) : null}
                      </Box>
                    ) : (
                      (product.hsn ?? "—")
                    )}
                  </td>
                </tr>
                <tr className="transition-colors duration-100 hover:bg-wash-2">
                  <td className={cn(bodyCell, "w-[180px] font-semibold text-muted")}>
                    Rack location
                  </td>
                  <td className={cn(bodyCell, "font-semibold text-ink")}>
                    {canPlace ? (
                      <Box className="flex items-center gap-2">
                        <Input
                          aria-label="Rack location"
                          value={rack}
                          onChange={(event) => setRack(event.target.value.toUpperCase())}
                          placeholder="A3-12"
                          className="w-[110px] font-mono"
                        />
                        <Input
                          aria-label="2nd slot"
                          value={alt}
                          onChange={(event) => setAlt(event.target.value.toUpperCase())}
                          placeholder="2nd slot"
                          className="w-[110px] font-mono"
                        />
                        <Button
                          type="button"
                          size="md"
                          disabled={!dirty || locationState.isLoading}
                          onClick={() => {
                            void dispatch(
                              saveLocation({
                                productId: product.productId,
                                rack: rack.trim(),
                                rackAlt: alt.trim(),
                              }),
                            )
                              .unwrap()
                              .then(() => onLocationSaved?.())
                              .catch(() => undefined);
                          }}
                        >
                          Save location
                        </Button>
                        {locationState.isError ? (
                          <Text className="text-[12.5px] text-rose">
                            {problemMessage(locationState.error, "Could not set the location")}
                          </Text>
                        ) : null}
                      </Box>
                    ) : (
                      locationLabel(product)
                    )}
                  </td>
                </tr>
                <tr className="transition-colors duration-100 hover:bg-wash-2">
                  <td className={cn(bodyCell, "w-[180px] font-semibold text-muted")}>
                    Online price
                  </td>
                  <td className={cn(bodyCell, "font-semibold text-ink")}>
                    {canPrice ? (
                      <form
                        aria-label="Set online price"
                        className="flex flex-wrap items-end gap-2"
                        onSubmit={(event) => {
                          event.preventDefault();
                          setPriceTouched(true);
                          if (priceProblem || onlineState.isLoading) return;
                          const amounts = onlineAmounts(onlineMrp, onlinePrice);
                          void dispatch(
                            saveOnlinePrice({
                              productId: product.productId,
                              onlineMrp: amounts.onlineMrp,
                              onlinePrice: amounts.onlinePrice,
                            }),
                          ).catch(() => undefined);
                        }}
                      >
                        <label className="flex flex-col gap-1 text-[12px] font-semibold text-muted">
                          Online MRP
                          <Input
                            name="onlineMrp"
                            inputMode="decimal"
                            autoComplete="off"
                            autoCorrect="off"
                            spellCheck={false}
                            required
                            aria-invalid={priceError ? true : undefined}
                            aria-describedby={priceError ? "online-price-error" : undefined}
                            value={onlineMrp}
                            onChange={(event) => setOnlineMrp(event.target.value)}
                            onBlur={() => setPriceTouched(true)}
                            placeholder="120.00"
                            className="w-[110px] font-mono"
                          />
                        </label>
                        <label className="flex flex-col gap-1 text-[12px] font-semibold text-muted">
                          Online price
                          <Input
                            name="onlinePrice"
                            inputMode="decimal"
                            autoComplete="off"
                            autoCorrect="off"
                            spellCheck={false}
                            required
                            aria-invalid={priceError ? true : undefined}
                            aria-describedby={priceError ? "online-price-error" : undefined}
                            value={onlinePrice}
                            onChange={(event) => setOnlinePrice(event.target.value)}
                            onBlur={() => setPriceTouched(true)}
                            placeholder="99.00"
                            className="w-[110px] font-mono"
                          />
                        </label>
                        <Button
                          type="submit"
                          size="md"
                          disabled={priceProblem !== null || onlineState.isLoading}
                        >
                          Save online price
                        </Button>
                        {listed ? (
                          <Button
                            type="button"
                            size="md"
                            variant="ghost"
                            disabled={clearState.isLoading}
                            onClick={() => {
                              void dispatch(clearPrice(product.productId)).catch(() => undefined);
                            }}
                          >
                            Clear online price
                          </Button>
                        ) : null}
                        {priceError ? (
                          <Text
                            id="online-price-error"
                            role="alert"
                            className="text-[12.5px] text-rose"
                          >
                            {priceError}
                          </Text>
                        ) : null}
                        {onlineState.isError || clearState.isError ? (
                          <Text className="text-[12.5px] text-rose">
                            {problemMessage(
                              onlineState.isError ? onlineState.error : clearState.error,
                              "Could not save the online price",
                            )}
                          </Text>
                        ) : null}
                      </form>
                    ) : listed ? (
                      <Text>
                        {inr(Number(product.onlinePrice))} · MRP {inr(Number(product.onlineMrp))}
                      </Text>
                    ) : (
                      <Text>Not listed online</Text>
                    )}
                  </td>
                </tr>
              </DataTable>
            </Box>
          ) : (
            <Box>
              <Text className={sectionLabel}>Batches · stock & expiry</Text>
              <DataTable
                headings={["Batch", "Expiry", "Qty", "Rate", "MRP", "Value"]}
                alignRight={[false, false, true, true, true, true]}
                footer={
                  batches.length > 0 ? (
                    <tr>
                      <td colSpan={2} className={footCell}>
                        Total
                      </td>
                      <td className={cn(footCell, "text-right tabular-nums")}>{stock}</td>
                      <td className={footCell} />
                      <td className={footCell} />
                      <td className={cn(footCell, "text-right whitespace-nowrap tabular-nums")}>
                        {inr(cost(product))}
                      </td>
                    </tr>
                  ) : null
                }
              >
                {batches.length === 0 ? (
                  <tr>
                    <td colSpan={6} className={bodyCell}>
                      <Text className="px-3.5 py-3.5 text-center text-[13px] text-muted">
                        No stock.
                      </Text>
                    </td>
                  </tr>
                ) : (
                  batches.map((batch) => (
                    <tr
                      key={batch.batchNo}
                      className="transition-colors duration-100 hover:bg-wash-2"
                    >
                      <td className={cn(bodyCell, "font-mono font-bold text-ink")}>
                        {batch.batchNo || "—"}
                      </td>
                      <td className={bodyCell}>
                        <ExpiryPill expiry={batch.expiry} />
                      </td>
                      <td className={cn(bodyCell, "text-right font-bold tabular-nums")}>
                        {batchStock(batch)}
                      </td>
                      <td
                        className={cn(
                          bodyCell,
                          "text-right font-semibold whitespace-nowrap tabular-nums",
                        )}
                      >
                        {inr(Number(batch.rate))}
                      </td>
                      <td
                        className={cn(
                          bodyCell,
                          "text-right font-semibold whitespace-nowrap tabular-nums",
                        )}
                      >
                        {inr(Number(batch.mrp))}
                      </td>
                      <td
                        className={cn(
                          bodyCell,
                          "text-right font-semibold whitespace-nowrap tabular-nums",
                        )}
                      >
                        {inr(Number(batch.rate) * batch.qty)}
                      </td>
                    </tr>
                  ))
                )}
              </DataTable>
              <Text className={cn(sectionLabel, "mt-5")}>Purchase history</Text>
              <DataTable
                headings={["Document", "Type", "Invoice", "Date", "Total"]}
                alignRight={[false, false, false, false, true]}
              >
                {history.isLoading ? (
                  <tr>
                    <td colSpan={5} className={bodyCell}>
                      <Text className="px-3.5 py-3.5 text-center text-[13px] text-muted">
                        Loading purchases
                      </Text>
                    </td>
                  </tr>
                ) : purchases.length === 0 ? (
                  <tr>
                    <td colSpan={5} className={bodyCell}>
                      <Text className="px-3.5 py-3.5 text-center text-[13px] text-muted">
                        No purchases recorded.
                      </Text>
                    </td>
                  </tr>
                ) : (
                  purchases.map((row) => (
                    <tr key={row.id} className="transition-colors duration-100 hover:bg-wash-2">
                      <td className={bodyCell}>
                        <Button
                          type="button"
                          variant="link"
                          className="font-mono text-[12.5px] font-bold"
                          onClick={() => navigate(`/purchases/${row.id}`)}
                        >
                          {row.id}
                        </Button>
                      </td>
                      <td className={cn(bodyCell, "font-semibold capitalize")}>{row.type}</td>
                      <td className={bodyCell}>{row.invoiceNo || "—"}</td>
                      <td className={cn(bodyCell, "whitespace-nowrap")}>
                        {row.invoiceDate || "—"}
                      </td>
                      <td
                        className={cn(
                          bodyCell,
                          "text-right font-bold whitespace-nowrap tabular-nums",
                        )}
                      >
                        {inr(Number(row.total))}
                      </td>
                    </tr>
                  ))
                )}
              </DataTable>
              <PageBar
                page={history.data?.page ?? historyPage}
                size={history.data?.size ?? 25}
                total={history.data?.total ?? purchases.length}
                onPage={setHistoryPage}
              />
            </Box>
          )}
        </Box>
        <Stack direction="row" justify="end" className="border-t border-line px-5 py-3.5">
          <Button type="button" variant="ghost" onClick={onClose}>
            Close
          </Button>
        </Stack>
      </Box>
    </Box>
  );
}

function DataTable({
  headings,
  alignRight,
  footer,
  children,
}: {
  headings: string[];
  alignRight: boolean[];
  footer?: ReactNode;
  children: ReactNode;
}) {
  return (
    <Box className="overflow-hidden rounded-md border border-line bg-paper shadow-sm">
      <Box className="overflow-x-auto">
        <table className="w-full border-separate border-spacing-0 [&_tbody_tr:last-child_td]:border-b-0">
          <thead>
            <tr>
              {headings.map((heading, index) => (
                <th key={heading} className={cn(headCell, alignRight[index] && "text-right")}>
                  {heading}
                </th>
              ))}
            </tr>
          </thead>
          <tbody>{children}</tbody>
          {footer ? <tfoot>{footer}</tfoot> : null}
        </table>
      </Box>
    </Box>
  );
}

function ExpiryPill({ expiry }: { expiry: string }) {
  return (
    <span
      className={cn(
        "inline-flex items-center rounded-full px-[9px] py-[3px] text-[11px] font-bold whitespace-nowrap",
        pillTone[expiryTone(expiry)],
      )}
    >
      {expiryLabel(expiry)}
    </span>
  );
}
