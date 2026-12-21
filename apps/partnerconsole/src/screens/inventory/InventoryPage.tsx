import { useEffect, useRef, useState } from "react";
import { useNavigate } from "react-router-dom";
import {
  Box,
  Button,
  CardLine,
  DataTable,
  FilterChip,
  FilterField,
  FitText,
  Input,
  Stack,
  Text,
  Toggle,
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
import { saveServerCsv } from "@/libs/utils/csvUtils/csv";
import { withQuery } from "@/services/http";
import { usePageExport } from "@/components/organisms/PageChrome/PageChromeContext";
import {
  loadInventory,
  saveOnlineSellable,
  saveSellLoose,
  selectInventory,
  selectInventoryLoose,
  selectInventoryOnlineSellable,
} from "@/store/slices/inventory";
import { cn } from "@/libs/utils/className";
import {
  canSellLoose,
  cost,
  expiringCost,
  expiryLabel,
  expiryTone,
  inr,
  inventoryAccess,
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
  const looseState = asyncView(useAppSelector(selectInventoryLoose));
  const onlineSellableState = asyncView(useAppSelector(selectInventoryOnlineSellable));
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
  usePageExport(
    access.export
      ? {
          run: () =>
            saveServerCsv(
              "inventory.csv",
              withQuery("/pharmacy/inventory/export", {
                q: needle || undefined,
                filter: filter === "all" ? undefined : filter,
              }),
            ),
        }
      : null,
  );

  if (list.isLoading && !list.data && productCache.current.length === 0) {
    return <Text className="text-sm text-muted">Loading inventory</Text>;
  }

  return (
    <Box className="mx-auto max-w-[1680px]">
      {list.isError ? (
        <Text className="mb-3 text-13 font-bold text-rose" role="alert">
          {problemMessage(list.error, "Could not load inventory")}
        </Text>
      ) : null}
      {looseState.isError ? (
        <Text className="mb-3 text-13 font-bold text-rose" role="alert">
          {problemMessage(looseState.error, "Could not update sell loose")}
        </Text>
      ) : null}
      {onlineSellableState.isError ? (
        <Text className="mb-3 text-13 font-bold text-rose" role="alert">
          {problemMessage(onlineSellableState.error, "Could not update online sellable")}
        </Text>
      ) : null}
      <Box className="mb-4 flex items-center justify-end gap-2">
        <Box className="flex gap-2">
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
      <DataTable
        rows={products}
        rowKey={(product) => product.productId}
        empty="No products match this filter."
        onRowActivate={(product) => setSelected(product.productId)}
        columns={[
          {
            key: "product",
            header: "Product",
            headerClassName: "max-w-[200px] xl:max-w-[168px]",
            cellClassName: "max-w-[200px] xl:max-w-[168px]",
            render: (product) => {
              const subtitle = [tableComposition(product.composition), product.marketer]
                .filter(Boolean)
                .join(" · ");
              return (
                <>
                  <Text className="text-13 font-bold break-words whitespace-normal text-ink">
                    {product.name}
                  </Text>
                  <Text className="text-xs leading-normal text-ink-2">{subtitle || "—"}</Text>
                </>
              );
            },
          },
          {
            key: "location",
            header: "Location",
            cellClassName: "whitespace-nowrap",
            render: (product) => locationLabel(product),
          },
          {
            key: "type",
            header: "Type",
            headerClassName: "xl:hidden",
            cellClassName: "whitespace-nowrap xl:hidden",
            render: (product) =>
              product.type ? (
                <Text
                  as="span"
                  className="inline-flex items-center rounded-full bg-gray-pill px-[9px] py-[3px] text-xs font-bold text-muted"
                >
                  {product.type}
                </Text>
              ) : (
                "—"
              ),
          },
          {
            key: "batches",
            header: "Batches",
            align: "right",
            cellClassName: "font-semibold",
            render: (product) =>
              product.batches.filter((batch) => batch.qty > 0 || (batch.looseQty ?? 0) > 0).length,
          },
          {
            key: "expiry",
            header: "Expiry",
            render: (product) => {
              const expiry = nearestExpiry(product);
              return expiry ? <ExpiryPill expiry={expiry} /> : "—";
            },
          },
          {
            key: "stock",
            header: "Stock",
            align: "right",
            cellClassName: (product) =>
              cn("font-bold", isOut(product) && "text-rose", isLow(product) && "text-gold-d"),
            render: (product) => stockLabel(product),
          },
          {
            key: "mrp",
            header: "MRP",
            align: "right",
            cellClassName: "font-bold whitespace-nowrap tabular-nums",
            render: (product) => {
              const shown = product.batches.filter(
                (batch) => batch.qty > 0 || (batch.looseQty ?? 0) > 0,
              );
              return shown[0] ? inr(Number(shown[0].mrp)) : "—";
            },
          },
          {
            key: "online",
            header: "Online",
            align: "right",
            cellClassName: "font-semibold whitespace-nowrap tabular-nums",
            render: (product) => (product.onlinePrice ? inr(Number(product.onlinePrice)) : "—"),
          },
          {
            key: "loose",
            header: "Sell loose",
            render: (product) => (
              <Toggle
                checked={product.sellLoose === true}
                disabled={!access.update || (!canSellLoose(product) && product.sellLoose !== true)}
                aria-label={`Sell loose for ${product.name}`}
                onChange={() => {
                  void dispatch(
                    saveSellLoose({
                      productId: product.productId,
                      sellLoose: product.sellLoose !== true,
                    }),
                  );
                }}
              />
            ),
          },
          {
            key: "onlineSellable",
            header: "Online Sellable",
            render: (product) => (
              <Toggle
                checked={product.onlineSellable !== false}
                disabled={!access.update}
                aria-label={`Online Sellable for ${product.name}`}
                onChange={() => {
                  void dispatch(
                    saveOnlineSellable({
                      productId: product.productId,
                      onlineSellable: product.onlineSellable === false,
                    }),
                  );
                }}
              />
            ),
          },
          {
            key: "value",
            header: "Value",
            align: "right",
            cellClassName: "font-semibold whitespace-nowrap tabular-nums",
            render: (product) => inr(cost(product)),
          },
        ]}
      />
      <PageBar
        page={list.data?.page ?? register.page}
        size={list.data?.size ?? 25}
        total={list.data?.total ?? products.length}
        onPage={(next) => register.setQuery({ page: next })}
      />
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
        "inline-flex items-center rounded-full px-[9px] py-[3px] text-xs font-bold whitespace-nowrap",
        pillTone[expiryTone(expiry)],
      )}
    >
      {expiryLabel(expiry)}
    </span>
  );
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
      <CardLine className="text-xs font-bold text-muted uppercase">{label}</CardLine>
      <FitText className="text-2xl font-bold text-dark">{value}</FitText>
      {hint ? <CardLine className="text-xs text-muted">{hint}</CardLine> : null}
    </Box>
  );
}
