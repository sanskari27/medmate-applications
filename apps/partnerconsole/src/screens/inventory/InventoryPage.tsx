import { useEffect, useRef, useState } from "react";
import { useNavigate } from "react-router-dom";
import {
  Box,
  Button,
  CardLine,
  FilterChip,
  FilterField,
  FitText,
  Input,
  Stack,
  Text,
} from "@medmate/ui";

import { PageBar } from "@/components/molecules/PageBar";
import { ProductDialog } from "@/components/organisms/ProductDialog/ProductDialog";
import { useDebounced } from "@/libs/hooks/useDebounced";
import { useRegisterQuery } from "@/libs/hooks/useRegisterQuery";
import { asyncView } from "@/libs/types/asyncState";
import { countLabel } from "@/libs/utils/countLabel";
import { problemMessage } from "@/libs/utils/problemMessage";
import { useAuthState } from "@/store/slices/auth";
import { useAppDispatch, useAppSelector } from "@/store/hooks";
import { findInventory, loadInventory, selectInventory } from "@/store/slices/inventory";
import { cn } from "@/libs/utils/className";
import {
  cost,
  expiringCost,
  expiryLabel,
  expiryTone,
  inr,
  inventoryAccess,
  inventoryCsv,
  isExpiring,
  isLow,
  isOut,
  locationLabel,
  nearestExpiry,
  retail,
  stockLabel,
  tableComposition,
  units,
  type ExpiryTone,
  type InventoryFilter,
  type InventoryProduct,
} from "@/libs/utils/inventoryUtils/model";

const headCell =
  "sticky top-0 z-[1] border-b border-line bg-wash-2 px-3.5 py-[11px] text-left text-xs font-bold tracking-[0.07em] whitespace-nowrap text-muted uppercase";
const bodyCell = "border-b border-line px-3.5 py-[11px] align-middle text-[13px] text-ink-2";
const pillTone: Record<ExpiryTone, string> = {
  rose: "bg-rose-bg text-rose",
  gold: "bg-amber-bg text-gold-d",
  gray: "bg-gray-pill text-muted",
};

const FILTERS: { id: InventoryFilter; label: string }[] = [
  { id: "all", label: "All" },
  { id: "low", label: "Low stock" },
  { id: "out", label: "Out of stock" },
  { id: "expiring", label: "Expiring" },
  { id: "expired", label: "Expired" },
];

const FILTER_IDS: InventoryFilter[] = ["all", "low", "out", "expiring", "expired"];

export function InventoryPage() {
  const navigate = useNavigate();
  const register = useRegisterQuery();
  const { session } = useAuthState();
  const access = inventoryAccess(session?.account.pharmacyRole, session?.account.permissions);
  const stored = register.get("filter");
  const filter: InventoryFilter = FILTER_IDS.includes(stored as InventoryFilter)
    ? (stored as InventoryFilter)
    : "all";
  const [selected, setSelected] = useState<string | null>(null);
  const needle = useDebounced(register.q.trim());
  const dispatch = useAppDispatch();
  const list = asyncView(useAppSelector(selectInventory));
  const [exporting, setExporting] = useState(false);
  useEffect(() => {
    void dispatch(
      loadInventory({
        page: register.page,
        size: 25,
        q: needle || undefined,
        filter: filter === "all" ? undefined : filter,
      }),
    );
  }, [dispatch, filter, needle, register.page]);
  const productCache = useRef<InventoryProduct[]>([]);
  if (list.data?.products) productCache.current = list.data.products;
  const products = list.data?.products ?? productCache.current;
  const summary = list.data?.summary;
  const stockUnits =
    summary?.unitCount ?? products.reduce((sum, product) => sum + units(product), 0);
  const outCount = summary?.outCount ?? products.filter(isOut).length;
  const skuCount = summary?.skuCount ?? products.length;
  const costValue = summary
    ? money(summary.cost)
    : products.reduce((sum, product) => sum + cost(product), 0);
  const retailValue = summary
    ? money(summary.retail)
    : products.reduce((sum, product) => sum + retail(product), 0);
  const lowAndOut =
    summary?.lowCount ??
    products.filter((product) => units(product) <= product.reorderLevel).length;
  const expiringCount =
    summary?.expiringCount ?? products.filter((product) => isExpiring(product)).length;
  const expiringValue = summary
    ? money(summary.expiringCost)
    : products.reduce((sum, product) => sum + expiringCost(product), 0);

  async function exportFiltered() {
    const collected: InventoryProduct[] = [];
    let pageNo = 1;
    let total = Number.POSITIVE_INFINITY;
    setExporting(true);
    try {
      while (collected.length < total) {
        const page = await dispatch(
          findInventory({
            page: pageNo,
            size: 100,
            q: needle || undefined,
            filter: filter === "all" ? undefined : filter,
          }),
        ).unwrap();
        collected.push(...page.products);
        total = page.total ?? collected.length;
        if (page.products.length === 0) break;
        pageNo += 1;
      }
      download(inventoryCsv(collected));
    } finally {
      setExporting(false);
    }
  }

  if (list.isLoading && !list.data && productCache.current.length === 0) {
    return <Text className="text-[13.5px] text-muted">Loading inventory</Text>;
  }

  return (
    <Box className="mx-auto max-w-[1680px]">
      {list.isError ? (
        <Text className="mb-3 text-[12.5px] font-bold text-rose" role="alert">
          {problemMessage(list.error, "Could not load inventory")}
        </Text>
      ) : null}
      <Box className="mb-4 flex items-center justify-end gap-2">
        <Box className="flex gap-2">
          {access.export ? (
            <Button
              type="button"
              variant="ghost"
              disabled={exporting}
              onClick={() => void exportFiltered()}
            >
              Export
            </Button>
          ) : null}
          {access.purchase ? (
            <Button type="button" onClick={() => navigate("/purchases?new=1")}>
              Purchase
            </Button>
          ) : null}
        </Box>
      </Box>
      <Box className="mb-4 grid min-w-0 grid-cols-[repeat(auto-fit,minmax(min(100%,168px),1fr))] gap-3">
        <Stat label="Total SKUs" value={String(skuCount)} hint={countLabel(stockUnits, "unit")} />
        <Stat label="Stock value at cost" value={inr(costValue)} />
        <Stat label="Retail value at MRP" value={inr(retailValue)} />
        <Stat
          label="Low and out of stock"
          value={String(lowAndOut)}
          hint={`${outCount} out of stock`}
          onClick={() => register.setQuery({ filter: "low" })}
        />
        <Stat
          label="Expiring within 4 months"
          value={String(expiringCount)}
          hint={inr(expiringValue)}
          onClick={() => register.setQuery({ filter: "expiring" })}
        />
      </Box>
      <Stack direction="row" align="end" wrap className="mb-3 gap-3">
        <FilterField label="Stock">
          <Stack direction="row" wrap className="gap-2">
            {FILTERS.map((item) => (
              <FilterChip
                key={item.id}
                pressed={filter === item.id}
                onClick={() => register.setQuery({ filter: item.id === "all" ? null : item.id })}
              >
                {item.label}
              </FilterChip>
            ))}
          </Stack>
        </FilterField>
        <FilterField label="Search" className="w-[280px]">
          <Input
            aria-label="Search inventory"
            placeholder="Name, batch, rack, manufacturer…"
            value={register.q}
            onChange={(event) => register.setQuery({ q: event.target.value })}
          />
        </FilterField>
      </Stack>
      <Box className="overflow-hidden rounded-md border border-line bg-paper shadow-sm">
        <Box className="overflow-x-auto">
          <table className="w-full border-separate border-spacing-0 text-[13px] [&_tbody_tr:last-child_td]:border-b-0">
            <thead>
              <tr>
                {[
                  "Product",
                  "Location",
                  "Type",
                  "Batches",
                  "Expiry",
                  "Stock",
                  "MRP",
                  "Online",
                  "Value",
                ].map((heading) => (
                  <th
                    key={heading}
                    className={cn(
                      headCell,
                      heading === "Type" && "xl:hidden",
                      heading === "Product" && "max-w-[200px] xl:max-w-[168px]",
                      ["Batches", "Stock", "MRP", "Online", "Value"].includes(heading) &&
                        "text-right",
                    )}
                  >
                    {heading}
                  </th>
                ))}
              </tr>
            </thead>
            <tbody>
              {products.map((product) => {
                const shown = product.batches.filter(
                  (batch) => batch.qty > 0 || (batch.looseQty ?? 0) > 0,
                );
                const expiry = nearestExpiry(product);
                const subtitle = [tableComposition(product.composition), product.marketer]
                  .filter(Boolean)
                  .join(" · ");
                return (
                  <tr
                    key={product.productId}
                    className="cursor-pointer transition-colors duration-100 hover:bg-wash-2"
                    onClick={() => setSelected(product.productId)}
                  >
                    <td className={cn(bodyCell, "max-w-[200px] xl:max-w-[168px]")}>
                      <Button
                        type="button"
                        variant="link"
                        className="h-auto min-w-0 w-full max-w-full justify-start text-left text-[13px] font-bold break-words whitespace-normal text-ink"
                        onClick={() => setSelected(product.productId)}
                      >
                        {product.name}
                      </Button>
                      <Text className="text-[12px] leading-normal text-ink-2">
                        {subtitle || "—"}
                      </Text>
                    </td>
                    <td className={cn(bodyCell, "font-mono whitespace-nowrap")}>
                      {locationLabel(product)}
                    </td>
                    <td className={cn(bodyCell, "whitespace-nowrap xl:hidden")}>
                      {product.type ? (
                        <Text
                          as="span"
                          className="inline-flex items-center rounded-full bg-gray-pill px-[9px] py-[3px] text-[11px] font-bold text-muted"
                        >
                          {product.type}
                        </Text>
                      ) : (
                        "—"
                      )}
                    </td>
                    <td className={cn(bodyCell, "text-right font-semibold")}>{shown.length}</td>
                    <td className={bodyCell}>{expiry ? <ExpiryPill expiry={expiry} /> : "—"}</td>
                    <td
                      className={cn(
                        bodyCell,
                        "text-right font-bold",
                        isOut(product) && "text-rose",
                        isLow(product) && "text-gold-d",
                      )}
                    >
                      {stockLabel(product)}
                    </td>
                    <td
                      className={cn(
                        bodyCell,
                        "text-right font-bold whitespace-nowrap tabular-nums",
                      )}
                    >
                      {shown[0] ? inr(Number(shown[0].mrp)) : "—"}
                    </td>
                    <td
                      className={cn(
                        bodyCell,
                        "text-right font-semibold whitespace-nowrap tabular-nums",
                      )}
                    >
                      {product.onlinePrice ? inr(Number(product.onlinePrice)) : "—"}
                    </td>
                    <td
                      className={cn(
                        bodyCell,
                        "text-right font-semibold whitespace-nowrap tabular-nums",
                      )}
                    >
                      {inr(cost(product))}
                    </td>
                  </tr>
                );
              })}
              {products.length === 0 ? (
                <tr>
                  <td colSpan={9} className={bodyCell}>
                    <Text className="px-3.5 py-8 text-center text-[13px] text-muted">
                      No products match this filter.
                    </Text>
                  </td>
                </tr>
              ) : null}
            </tbody>
          </table>
        </Box>
        <PageBar
          page={list.data?.page ?? register.page}
          size={list.data?.size ?? 25}
          total={list.data?.total ?? products.length}
          onPage={(next) => register.setQuery({ page: next })}
        />
      </Box>
      {selected ? (
        <ProductDialog
          product={products.find((product) => product.productId === selected) ?? null}
          onClose={() => setSelected(null)}
        />
      ) : null}
    </Box>
  );
}

function money(value: string) {
  const parsed = Number(value);
  return Number.isFinite(parsed) ? parsed : 0;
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

function download(csv: string) {
  const blob = new Blob([csv], { type: "text/csv" });
  const url = URL.createObjectURL(blob);
  const link = document.createElement("a");
  link.href = url;
  link.download = "inventory.csv";
  link.click();
  URL.revokeObjectURL(url);
}

function Stat({
  label,
  value,
  hint,
  onClick,
}: {
  label: string;
  value: string;
  hint?: string;
  onClick?: () => void;
}) {
  return (
    <Box
      className="min-w-0 max-w-full overflow-hidden rounded-md border border-line bg-paper p-4"
      onClick={onClick}
    >
      <CardLine className="text-[11px] font-bold text-muted uppercase">{label}</CardLine>
      <FitText className="text-[22px] font-bold text-dark">{value}</FitText>
      {hint ? <CardLine className="text-[12px] text-muted">{hint}</CardLine> : null}
    </Box>
  );
}
