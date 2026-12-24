import { useEffect, useRef, useState } from "react";
import { useNavigate } from "react-router-dom";
import { Box, Button, DataTable, FilterChip, Stack, Text, Toggle } from "@medmate/ui";

import { FilterBar, SearchField } from "@/components/molecules/FilterBar/FilterBar";
import { StatStrip } from "@/components/molecules/StatStrip/StatStrip";
import { PageBar } from "@/components/molecules/PageBar";
import {
  TonePill,
  NameCell,
  hashTone,
  expiryPillTone,
} from "@/components/molecules/TonePill/TonePill";
import { LabelsDialog } from "@/components/organisms/LabelsDialog";
import { ProductDialog } from "@/components/organisms/ProductDialog/ProductDialog";
import { AdjustmentsDialog } from "./components/AdjustmentsDialog";
import { AdjustStockDialog } from "./components/AdjustStockDialog";
import { useDebounced } from "@/libs/hooks/useDebounced";
import { useRegisterQuery } from "@/libs/hooks/useRegisterQuery";
import { asyncView } from "@/libs/types/asyncState";
import { countLabel } from "@/libs/utils/countLabel";
import { problemMessage } from "@/libs/utils/problemMessage";
import { useAuthState } from "@/store/slices/auth";
import { useAppDispatch, useAppSelector } from "@/store/hooks";
import { saveServerCsv } from "@/libs/utils/csvUtils/csv";
import { withQuery } from "@/services/http";
import { PageActions } from "@/components/organisms/PageChrome/PageActions";
import { usePageExport } from "@/components/organisms/PageChrome/PageChromeContext";
import {
  loadInventory,
  saveOnlineSellable,
  saveSellLoose,
  selectInventory,
  selectInventoryLoose,
  selectInventoryOnlineSellable,
} from "@/store/slices/inventory";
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
  quantityLabel,
  retail,
  stockLabel,
  tableComposition,
  units,
  type InventoryFilter,
  type InventoryProduct,
} from "@/libs/utils/inventoryUtils/model";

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
  const [showPast, setShowPast] = useState(false);
  const [adjusting, setAdjusting] = useState(false);
  const [selected, setSelected] = useState<string | null>(null);
  // Ticked products are kept whole: they stay ticked when the page or the search moves on.
  const [ticked, setTicked] = useState<Map<string, InventoryProduct>>(new Map());
  const [labelling, setLabelling] = useState(false);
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
  const allTicked =
    products.length > 0 && products.every((product) => ticked.has(product.productId));
  function tick(changed: InventoryProduct[], on: boolean) {
    setTicked((current) => {
      const next = new Map(current);
      for (const product of changed) {
        if (on) next.set(product.productId, product);
        else next.delete(product.productId);
      }
      return next;
    });
  }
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
      <PageActions>
        <Button type="button" variant="ghost" onClick={() => setShowPast(true)}>
          Past adjustments
        </Button>
      </PageActions>
      {access.adjust ? (
        <PageActions>
          <Button type="button" variant="secondary" onClick={() => setAdjusting(true)}>
            Adjust stock
          </Button>
        </PageActions>
      ) : null}
      {access.purchase ? (
        <PageActions>
          <Button type="button" onClick={() => navigate("/purchases?new=1")}>
            Purchase
          </Button>
        </PageActions>
      ) : null}
      <StatStrip
        items={[
          { label: "Total SKUs", value: String(skuCount), hint: countLabel(stockUnits, "unit") },
          { label: "Stock value at cost", value: inr(costValue) },
          { label: "Retail value at MRP", value: inr(retailValue) },
          {
            label: "Low and out of stock",
            value: String(lowAndOut),
            hint: `${outCount} out of stock`,
            valueClass: lowAndOut > 0 ? "text-gold-d" : undefined,
            onClick: () => register.setQuery({ filter: "low" }),
          },
          {
            label: "Expiring within 4 months",
            value: String(expiringCount),
            hint: inr(expiringValue),
            valueClass: expiringCount > 0 ? "text-gold-d" : undefined,
            onClick: () => register.setQuery({ filter: "expiring" }),
          },
        ]}
      />
      <FilterBar label="Inventory filters">
        <SearchField
          label="Search inventory"
          placeholder="Name, batch, rack, manufacturer…"
          value={register.q}
          onChange={(value) => register.setQuery({ q: value })}
        />
        <Stack direction="row" wrap className="gap-1.5">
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
      </FilterBar>
      {ticked.size > 0 ? (
        <Stack direction="row" align="center" gap={2} className="mb-3">
          <Text className="text-13 font-semibold">{countLabel(ticked.size, "product")} ticked</Text>
          <Button type="button" size="sm" onClick={() => setLabelling(true)}>
            Print labels
          </Button>
          <Button type="button" size="sm" variant="ghost" onClick={() => setTicked(new Map())}>
            Clear
          </Button>
        </Stack>
      ) : null}
      <DataTable
        rows={products}
        rowKey={(product) => product.productId}
        empty="No products match this filter."
        onRowActivate={(product) => setSelected(product.productId)}
        columns={[
          {
            key: "tick",
            header: (
              <input
                type="checkbox"
                className="h-4 w-4 accent-mid"
                aria-label="Tick all products on this page"
                checked={allTicked}
                onChange={(event) => tick(products, event.target.checked)}
              />
            ),
            render: (product) => (
              <input
                type="checkbox"
                className="h-4 w-4 accent-mid"
                aria-label={`Tick ${product.name}`}
                checked={ticked.has(product.productId)}
                onChange={(event) => tick([product], event.target.checked)}
              />
            ),
          },
          {
            key: "product",
            header: "Product",
            headerClassName: "max-w-[200px] xl:max-w-[168px]",
            cellClassName: "max-w-[200px] xl:max-w-[168px]",
            render: (product) => {
              const pack = [product.form, product.pack].filter(Boolean).join(" · ");
              const qty = quantityLabel(product);
              const subtitle = [
                pack || (qty === "—" ? "" : qty),
                tableComposition(product.composition),
                product.marketer,
              ]
                .filter(Boolean)
                .join(" · ");
              return (
                <NameCell
                  title={
                    <>
                      {product.name}
                      {product.prescriptionRequired ? (
                        <TonePill tone="rose" className="ml-1.5">
                          Rx
                        </TonePill>
                      ) : null}
                    </>
                  }
                  subtitle={subtitle || "—"}
                />
              );
            },
          },
          {
            key: "location",
            header: "Location",
            cellClassName: "whitespace-nowrap",
            render: (product) => {
              const location = locationLabel(product);
              return location === "—" ? (
                <TonePill>Unassigned</TonePill>
              ) : (
                <TonePill tone="teal">{location}</TonePill>
              );
            },
          },
          {
            key: "type",
            header: "Type",
            cellClassName: "whitespace-nowrap",
            render: (product) =>
              product.type ? (
                <TonePill tone={hashTone(product.type)}>{product.type}</TonePill>
              ) : (
                "—"
              ),
          },
          {
            key: "batch",
            header: "Batch",
            cellClassName: "font-semibold whitespace-nowrap",
            render: (product) => {
              const held = product.batches.filter(
                (batch) => batch.qty > 0 || (batch.looseQty ?? 0) > 0,
              );
              const nearest = [...held].sort((a, b) => a.expiry.localeCompare(b.expiry))[0];
              if (!nearest) return "—";
              const batchNo = nearest.batchNo || "—";
              return held.length > 1 ? `${batchNo} · ${held.length}` : batchNo;
            },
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
            render: (product) => (
              <TonePill tone={isOut(product) ? "rose" : isLow(product) ? "amber" : "green"}>
                {stockLabel(product)}
              </TonePill>
            ),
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
            render: (product) =>
              product.onlineSellable === false || !product.onlinePrice
                ? "—"
                : inr(Number(product.onlinePrice)),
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
      {showPast ? <AdjustmentsDialog onClose={() => setShowPast(false)} /> : null}
      {adjusting ? <AdjustStockDialog onClose={() => setAdjusting(false)} /> : null}
      {labelling ? (
        <LabelsDialog
          items={[...ticked.values()].map((product) => ({
            productId: product.productId,
            name: product.name,
            copies: product.batches.reduce((sum, batch) => sum + batch.qty, 0),
          }))}
          onClose={() => setLabelling(false)}
        />
      ) : null}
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
  return <TonePill tone={expiryPillTone(expiryTone(expiry))}>{expiryLabel(expiry)}</TonePill>;
}
