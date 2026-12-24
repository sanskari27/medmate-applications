import { useEffect, useMemo, useState, type ReactNode } from "react";
import { useNavigate } from "react-router-dom";
import {
  AmountInput,
  Box,
  Button,
  DataTable,
  Heading,
  Input,
  Stack,
  Text,
  Toggle,
} from "@medmate/ui";
import { PageBar } from "@/components/molecules/PageBar";
import { TonePill } from "@/components/molecules/TonePill/TonePill";
import { cn } from "@/libs/utils/className";
import { asyncView } from "@/libs/types/asyncState";
import { displayDate } from "@/libs/utils/dateUtils";
import { problemMessage } from "@/libs/utils/problemMessage";
import { useAuthState } from "@/store/slices/auth";
import { useAppDispatch, useAppSelector } from "@/store/hooks";
import {
  clearPrice,
  saveHsn,
  saveLocation,
  saveOnlinePrice,
  saveOnlineSellable,
  saveReorder,
  saveSellLoose,
  selectInventoryHsn,
  selectInventoryLocation,
  selectInventoryLoose,
  selectInventoryOnlineSellable,
  selectInventoryPrice,
  selectInventoryReorder,
} from "@/store/slices/inventory";
import { loadPurchases, selectPurchases } from "@/store/slices/purchases";
import { typeLabel } from "@/libs/utils/purchasesUtils/model";
import {
  batchStock,
  canSellLoose,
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
  quantityLabel,
  reorderProblem,
  retail,
  units,
  type ExpiryTone,
  type InventoryProduct,
} from "@/libs/utils/inventoryUtils/model";
import { ProductLabel } from "./ProductLabel";

const footCell =
  "border-t-2 border-line-2 bg-wash-2 px-3.5 py-[11px] text-13 font-extrabold text-ink-2";
const sectionLabel = "mb-2 text-xs font-extrabold tracking-[0.08em] text-faint uppercase";
const panel = "rounded-md border border-line bg-wash-2 p-3.5";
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
  const [reorder, setReorder] = useState(String(product?.reorderLevel ?? 0));
  const [reorderTouched, setReorderTouched] = useState(false);
  const dispatch = useAppDispatch();
  const locationState = asyncView(useAppSelector(selectInventoryLocation));
  const hsnState = asyncView(useAppSelector(selectInventoryHsn));
  const reorderState = asyncView(useAppSelector(selectInventoryReorder));
  const onlineState = asyncView(useAppSelector(selectInventoryPrice));
  const looseState = asyncView(useAppSelector(selectInventoryLoose));
  const onlineSellableState = asyncView(useAppSelector(selectInventoryOnlineSellable));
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
    setReorder(String(product?.reorderLevel ?? 0));
    setReorderTouched(false);
    setHistoryPage(1);
  }, [product]);
  if (!product) return null;
  const priceProblem = onlinePriceProblem(onlineMrp, onlinePrice);
  const priceError = priceTouched ? priceProblem : null;
  const hsnError = hsnTouched ? hsnProblem(hsn) : null;
  const hsnDirty = hsn.trim() !== (product.hsn ?? "");
  const reorderError = reorderTouched ? reorderProblem(reorder) : null;
  const reorderDirty = reorder.trim() !== String(product.reorderLevel);
  const listed = Boolean(product.onlineMrp && product.onlinePrice);
  const stock = units(product);
  const purchases = history.data?.purchases ?? [];
  const expiry = nearestExpiry(product);
  const dirty =
    rack.trim().toUpperCase() !== (product.rack ?? "").trim().toUpperCase() ||
    alt.trim().toUpperCase() !== (product.rackAlt ?? "").trim().toUpperCase();
  const looseOn = product.sellLoose === true;
  const onlineOn = product.onlineSellable !== false;
  const looseLocked = !canPrice || (!canSellLoose(product) && !looseOn);
  const identity = [product.marketer, product.form, product.pack].filter(Boolean).join(" · ");
  const looseHint =
    !canSellLoose(product) && !looseOn
      ? product.looselySellable === true
        ? "Pack size is missing, so this product cannot be sold loose."
        : "The catalog does not allow loose selling for this product."
      : null;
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
            <Heading level={3} className="text-base">
              {product.name}
            </Heading>
            {identity ? (
              <Text className="mt-0.5 truncate text-13 text-muted">{identity}</Text>
            ) : null}
            {isOut(product) || isLow(product) ? (
              <Text className="mt-1 flex w-fit rounded-full bg-rose-bg px-[9px] py-[3px] text-xs font-bold text-rose">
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
            <Box className="flex flex-col gap-3">
              <Box className="grid grid-cols-2 gap-2 sm:grid-cols-4">
                <Metric label="Stock" value={String(stock)} />
                <Metric label="Cost value" value={inr(cost(product))} />
                <Metric label="Retail value" value={inr(retail(product))} />
                <Metric
                  label="Nearest expiry"
                  value={expiry ? <ExpiryPill expiry={expiry} /> : "—"}
                />
              </Box>
              <Box className={panel}>
                <Text className={sectionLabel}>Product</Text>
                <Detail label="Composition" value={product.composition ?? "—"} />
                <Box className="mt-3 grid grid-cols-2 gap-x-4 gap-y-3">
                  <Detail label="Marketer" value={product.marketer ?? "—"} />
                  <Detail label="Form" value={product.form ?? "—"} />
                  <Detail label="Packaging type" value={product.packagingType ?? "—"} />
                  <Detail label="Quantity" value={quantityLabel(product)} />
                  <Detail label="Pack" value={product.pack ?? "—"} />
                  <Detail label="Type" value={product.type ?? "—"} />
                </Box>
              </Box>
              <Box className={panel}>
                <Text className={sectionLabel}>Barcode</Text>
                <ProductLabel product={product} />
              </Box>
              <Box className={panel}>
                <Text className={sectionLabel}>Selling</Text>
                <Box className="flex items-center justify-between gap-3">
                  <Box className="min-w-0">
                    <Text as="span" className="text-13 font-semibold">
                      Sell loose
                    </Text>
                    <Text className="mt-0.5 text-xs text-muted">
                      Units per pack{" "}
                      {product.unitsPerPack == null ? "—" : String(product.unitsPerPack)}
                    </Text>
                    {looseHint ? (
                      <Text className="mt-1 text-xs text-muted">{looseHint}</Text>
                    ) : null}
                  </Box>
                  <Toggle
                    checked={looseOn}
                    disabled={looseLocked || looseState.isLoading}
                    aria-label="Sell loose"
                    onChange={() => {
                      void dispatch(
                        saveSellLoose({ productId: product.productId, sellLoose: !looseOn }),
                      ).catch(() => undefined);
                    }}
                  />
                </Box>
                {looseState.isError ? (
                  <Text className="mt-2 text-13 text-rose">
                    {problemMessage(looseState.error, "Could not update sell loose")}
                  </Text>
                ) : null}
                <Box className="mt-3 flex items-center justify-between gap-3">
                  <Box className="min-w-0">
                    <Text as="span" className="text-13 font-semibold">
                      Online Sellable
                    </Text>
                    <Text className="mt-0.5 text-xs text-muted">
                      When off, customers cannot buy this product from this pharmacy.
                    </Text>
                  </Box>
                  <Toggle
                    checked={onlineOn}
                    disabled={!canPrice || onlineSellableState.isLoading}
                    aria-label="Online Sellable"
                    onChange={() => {
                      void dispatch(
                        saveOnlineSellable({
                          productId: product.productId,
                          onlineSellable: !onlineOn,
                        }),
                      ).catch(() => undefined);
                    }}
                  />
                </Box>
                {onlineSellableState.isError ? (
                  <Text className="mt-2 text-13 text-rose">
                    {problemMessage(onlineSellableState.error, "Could not update online sellable")}
                  </Text>
                ) : null}
              </Box>
              <Box className={panel}>
                <Text className={sectionLabel}>Reorder level</Text>
                <Text className="mb-2 text-xs text-muted">
                  Low-stock alert starts when qty is at or under this level. New products start at
                  20; set 2 for rarely sold items.
                </Text>
                {canPrice ? (
                  <Box className="flex flex-wrap items-center gap-2">
                    <Input
                      aria-label="Reorder level"
                      inputMode="numeric"
                      value={reorder}
                      onChange={(event) => setReorder(event.target.value)}
                      onBlur={() => setReorderTouched(true)}
                      className="w-[132px]"
                    />
                    <Button
                      type="button"
                      size="md"
                      disabled={
                        !reorderDirty || reorderProblem(reorder) !== null || reorderState.isLoading
                      }
                      onClick={() => {
                        setReorderTouched(true);
                        if (reorderProblem(reorder)) return;
                        void dispatch(
                          saveReorder({
                            productId: product.productId,
                            reorderLevel: Number(reorder.trim()),
                          }),
                        ).catch(() => undefined);
                      }}
                    >
                      Save reorder level
                    </Button>
                    {reorderError ? (
                      <Text role="alert" className="text-13 text-rose">
                        {reorderError}
                      </Text>
                    ) : null}
                    {reorderState.isError ? (
                      <Text className="text-13 text-rose">
                        {problemMessage(reorderState.error, "Could not save the reorder level")}
                      </Text>
                    ) : null}
                  </Box>
                ) : (
                  <Text className="font-semibold text-ink">{product.reorderLevel}</Text>
                )}
              </Box>
              <Box className={panel}>
                <Text className={sectionLabel}>HSN</Text>
                {canPrice ? (
                  <Box className="flex flex-wrap items-center gap-2">
                    <Input
                      aria-label="HSN"
                      inputMode="numeric"
                      value={hsn}
                      onChange={(event) => setHsnCode(event.target.value)}
                      onBlur={() => setHsnTouched(true)}
                      placeholder="30049011"
                      className="w-[132px]"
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
                      <Text role="alert" className="text-13 text-rose">
                        {hsnError}
                      </Text>
                    ) : null}
                    {hsnState.isError ? (
                      <Text className="text-13 text-rose">
                        {problemMessage(hsnState.error, "Could not save the HSN")}
                      </Text>
                    ) : null}
                  </Box>
                ) : (
                  <Text className="font-semibold text-ink">{product.hsn ?? "—"}</Text>
                )}
              </Box>
              <Box className={panel}>
                <Text className={sectionLabel}>Rack location</Text>
                {canPlace ? (
                  <Box className="flex flex-wrap items-center gap-2">
                    <Input
                      aria-label="Rack location"
                      value={rack}
                      onChange={(event) => setRack(event.target.value.toUpperCase())}
                      placeholder="A3-12"
                      className="w-[110px]"
                    />
                    <Input
                      aria-label="2nd slot"
                      value={alt}
                      onChange={(event) => setAlt(event.target.value.toUpperCase())}
                      placeholder="2nd slot"
                      className="w-[110px]"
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
                      <Text className="text-13 text-rose">
                        {problemMessage(locationState.error, "Could not set the location")}
                      </Text>
                    ) : null}
                  </Box>
                ) : (
                  <Text className="font-semibold text-ink">{locationLabel(product)}</Text>
                )}
              </Box>
              <Box className={panel}>
                <Text className={sectionLabel}>Online price</Text>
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
                    <label className="flex flex-col gap-1 text-xs font-semibold text-muted">
                      Online MRP
                      <AmountInput
                        name="onlineMrp"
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
                        className="w-[110px]"
                      />
                    </label>
                    <label className="flex flex-col gap-1 text-xs font-semibold text-muted">
                      Online price
                      <AmountInput
                        name="onlinePrice"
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
                        className="w-[110px]"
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
                      <Text id="online-price-error" role="alert" className="text-13 text-rose">
                        {priceError}
                      </Text>
                    ) : null}
                    {onlineState.isError || clearState.isError ? (
                      <Text className="text-13 text-rose">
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
              </Box>
            </Box>
          ) : (
            <Box>
              <Text className={sectionLabel}>Batches · stock & expiry</Text>
              <DataTable
                rows={batches}
                rowKey={(batch) => batch.batchNo}
                empty="No stock."
                footer={
                  batches.length > 0 ? (
                    <tr>
                      <td colSpan={2} className={footCell}>
                        Total
                      </td>
                      <td className={cn(footCell, "text-right tabular-nums")}>{stock}</td>
                      <td className={footCell} />
                      <td className={footCell} />
                      <td className={footCell} />
                      <td className={cn(footCell, "text-right whitespace-nowrap tabular-nums")}>
                        {inr(cost(product))}
                      </td>
                    </tr>
                  ) : null
                }
                columns={[
                  {
                    key: "batch",
                    header: "Batch",
                    cellClassName: "font-bold text-ink",
                    render: (batch) => batch.batchNo || "—",
                  },
                  {
                    key: "expiry",
                    header: "Expiry",
                    render: (batch) => <ExpiryPill expiry={batch.expiry} />,
                  },
                  {
                    key: "qty",
                    header: "Qty",
                    align: "right",
                    cellClassName: "font-bold tabular-nums",
                    render: (batch) => batchStock(batch),
                  },
                  {
                    key: "rate",
                    header: "Rate",
                    align: "right",
                    cellClassName: "font-semibold whitespace-nowrap tabular-nums",
                    render: (batch) => inr(Number(batch.rate)),
                  },
                  {
                    key: "mrp",
                    header: "MRP",
                    align: "right",
                    cellClassName: "font-semibold whitespace-nowrap tabular-nums",
                    render: (batch) => inr(Number(batch.mrp)),
                  },
                  {
                    key: "gst",
                    header: "GST",
                    align: "right",
                    cellClassName: "font-semibold whitespace-nowrap tabular-nums",
                    render: (batch) => (batch.gst == null ? "—" : `${batch.gst}%`),
                  },
                  {
                    key: "value",
                    header: "Value",
                    align: "right",
                    cellClassName: "font-semibold whitespace-nowrap tabular-nums",
                    render: (batch) => inr(Number(batch.rate) * batch.qty),
                  },
                ]}
              />
              <Text className={cn(sectionLabel, "mt-5")}>Purchase history</Text>
              <DataTable
                rows={purchases}
                rowKey={(row) => row.id}
                empty={history.isLoading ? "Loading purchases" : "No purchases recorded."}
                columns={[
                  {
                    key: "document",
                    header: "Document",
                    render: (row) => (
                      <Button
                        type="button"
                        variant="link"
                        className="text-13 font-bold"
                        onClick={() => navigate(`/purchases/${row.id}`)}
                      >
                        {row.id}
                      </Button>
                    ),
                  },
                  {
                    key: "type",
                    header: "Type",
                    render: (row) => (
                      <TonePill tone={row.type === "return" ? "rose" : "green"}>
                        {typeLabel(row.type)}
                      </TonePill>
                    ),
                  },
                  {
                    key: "distributor",
                    header: "Distributor",
                    render: (row) => row.distributorName || "—",
                  },
                  {
                    key: "invoice",
                    header: "Invoice",
                    render: (row) => row.invoiceNo || "—",
                  },
                  {
                    key: "date",
                    header: "Date",
                    cellClassName: "whitespace-nowrap",
                    render: (row) => displayDate(row.invoiceDate),
                  },
                  {
                    key: "total",
                    header: "Total",
                    align: "right",
                    cellClassName: "font-bold whitespace-nowrap tabular-nums",
                    render: (row) => inr(Number(row.total)),
                  },
                ]}
              />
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

function Detail({ label, value }: { label: string; value: ReactNode }) {
  return (
    <Box>
      <Text className="text-xs font-semibold text-muted">{label}</Text>
      <Text className="mt-0.5 text-13 font-semibold break-words text-ink">{value}</Text>
    </Box>
  );
}

function Metric({ label, value }: { label: string; value: ReactNode }) {
  return (
    <Box className="rounded-md border border-line bg-paper px-3 py-2.5">
      <Text className="text-xs font-semibold text-muted">{label}</Text>
      <Box className="mt-1 text-sm font-extrabold text-ink tabular-nums">{value}</Box>
    </Box>
  );
}

function ExpiryPill({ expiry }: { expiry: string }) {
  return (
    <span
      className={cn(
        "inline-flex items-center rounded-full px-[9px] py-[3px] text-xs font-bold whitespace-nowrap",
        pillTone[expiryTone(expiry)],
      )}
    >
      {expiryLabel(expiry)}
    </span>
  );
}
