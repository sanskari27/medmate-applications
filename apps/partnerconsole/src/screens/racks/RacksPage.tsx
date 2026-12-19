import { useEffect, useMemo, useState } from "react";
import { ProductDialog } from "@/components/organisms/ProductDialog/ProductDialog";
import { useTableQuery } from "@/libs/hooks/useTableQuery";
import { asyncView } from "@/libs/types/asyncState";
import { problemMessage } from "@/libs/utils/problemMessage";
import { useAppDispatch, useAppSelector } from "@/store/hooks";
import { useAuthState } from "@/store/slices/auth";
import { loadInventory, selectInventory } from "@/store/slices/inventory";
import {
  addRack,
  assignRacks,
  loadRacks,
  placeProduct,
  selectRacks,
  selectRacksSave,
} from "@/store/slices/racks";
import { Box, Button, CardLine, FitText, Input, Text } from "@medmate/ui";

import { IconPrint, IconReports, IconStore } from "@/components/atoms/Icon";
import { AssignLocations } from "./components/AssignLocations";
import { LabelSheet } from "./components/LabelSheet";
import { RackDialog } from "./components/RackDialog";
import { RackMap } from "./components/RackMap";
import type { InventoryProduct } from "@/libs/utils/inventoryUtils/model";
import type { RackPage } from "@/services/racks";
import {
  auditCsv,
  groupByLocation,
  racksAccess,
  unassignedProducts,
} from "@/screens/racks/model/model";

export function RacksPage() {
  const { session } = useAuthState();
  const access = racksAccess(session?.account.pharmacyRole, session?.account.permissions);
  const dispatch = useAppDispatch();
  const list = asyncView(useAppSelector(selectRacks));
  const stock = asyncView(useAppSelector(selectInventory));
  const bulkState = asyncView(useAppSelector(selectRacksSave));
  useEffect(() => {
    void dispatch(loadRacks());
    void dispatch(loadInventory({ page: 1, size: 100 }));
  }, [dispatch]);
  const [tab, setTab] = useState<"map" | "assign">("map");
  const [query, setQuery] = useTableQuery("racks");
  const [labels, setLabels] = useState(false);
  const [openRack, setOpenRack] = useState<string | null>(null);
  const [productId, setProductId] = useState<string | null>(null);
  const [dialogFault, setDialogFault] = useState("");
  const products = useMemo(
    () => rackProducts(list.data?.products, stock.data?.products ?? []),
    [list.data?.products, stock.data?.products],
  );
  const groups = useMemo(
    () => groupByLocation(products, list.data?.racks ?? []),
    [list.data?.racks, products],
  );
  const unassigned = unassignedProducts(products);
  const zones = new Set(groups.map((group) => group.zone));
  const detail = openRack ? groups.find((group) => group.code === openRack) : null;
  const selected = products.find((product) => product.productId === productId) ?? null;

  async function place(id: string, rack: string) {
    try {
      await dispatch(placeProduct({ productId: id, rack })).unwrap();
      void dispatch(loadInventory({ page: 1, size: 100 }));
      return null;
    } catch (error) {
      return problemMessage(error, "Could not set the location");
    }
  }

  if (list.isLoading) return <Text className="text-sm text-muted">Loading racks</Text>;
  if (list.isError) {
    return (
      <Text className="text-sm text-rose">
        {problemMessage(list.error, "Could not load racks")}
      </Text>
    );
  }

  return (
    <Box className="mx-auto max-w-[1680px]">
      <Box className="mb-[22px] grid min-w-0 grid-cols-[repeat(auto-fit,minmax(min(100%,168px),1fr))] gap-4">
        <Stat label="Racks created" value={String(groups.length)} hint="cupboards & shelves" />
        <Stat label="Racks / zones" value={String(zones.size)} hint="in use" />
        <Stat
          label="Medicines mapped"
          value={String(products.length - unassigned.length)}
          hint="with a location"
        />
        <Stat label="No location yet" value={String(unassigned.length)} hint="need allocating" />
      </Box>
      <Box className="mb-4 flex flex-wrap items-center gap-2.5">
        <Box className="inline-flex gap-0.5 rounded-sm border border-line bg-wash-2 p-0.5">
          <Button
            type="button"
            size="sm"
            variant={tab === "map" ? "primary" : "ghost"}
            className={tab === "map" ? undefined : "border-transparent bg-transparent shadow-none"}
            onClick={() => setTab("map")}
          >
            <IconStore size={14} /> Rack map
          </Button>
          <Button
            type="button"
            size="sm"
            variant={tab === "assign" ? "primary" : "ghost"}
            className={
              tab === "assign" ? undefined : "border-transparent bg-transparent shadow-none"
            }
            onClick={() => setTab("assign")}
          >
            Assign locations{unassigned.length ? ` · ${unassigned.length}` : ""}
          </Button>
        </Box>
        <Input
          aria-label="Search racks"
          placeholder="Search medicine or rack code (e.g. A3-12)…"
          value={query}
          onChange={(event) => setQuery(event.target.value)}
          className="min-w-[240px] flex-1"
        />
        {access.export ? (
          <Button
            type="button"
            variant="ghost"
            disabled={products.length === 0}
            onClick={() => download(auditCsv(products))}
          >
            <IconReports size={16} /> Audit Excel
          </Button>
        ) : null}
        <Button
          type="button"
          variant="ghost"
          disabled={groups.length === 0}
          onClick={() => setLabels(true)}
        >
          <IconPrint size={16} /> Print rack labels
        </Button>
      </Box>
      {tab === "map" ? (
        <RackMap
          groups={groups}
          query={query}
          unassigned={unassigned.length}
          canCreate={access.create}
          onCreate={async (code) => {
            try {
              await dispatch(addRack({ rack: code })).unwrap();
              return null;
            } catch (error) {
              return problemMessage(error, "Could not add the rack");
            }
          }}
          onOpen={setOpenRack}
          onProduct={setProductId}
          onAssign={() => setTab("assign")}
        />
      ) : (
        <AssignLocations
          products={products}
          query={query}
          canUpdate={access.update}
          fault={
            bulkState.isError
              ? problemMessage(bulkState.error, "Could not assign the location")
              : ""
          }
          onSave={(id, rack) => place(id, rack)}
          onBulk={async (ids, rack) => {
            try {
              await dispatch(assignRacks({ ids, rack })).unwrap();
              void dispatch(loadInventory({ page: 1, size: 100 }));
              return null;
            } catch (error) {
              return problemMessage(error, "Could not assign the location");
            }
          }}
        />
      )}
      {labels ? <LabelSheet groups={groups} onClose={() => setLabels(false)} /> : null}
      {detail ? (
        <RackDialog
          code={detail.code}
          items={detail.items}
          products={products}
          canUpdate={access.update}
          fault={dialogFault}
          onClose={() => {
            setOpenRack(null);
            setDialogFault("");
          }}
          onAdd={async (id) => {
            const problem = await place(id, detail.code);
            setDialogFault(problem ?? "");
          }}
          onProduct={setProductId}
        />
      ) : null}
      {selected ? (
        <ProductDialog
          product={selected}
          onClose={() => setProductId(null)}
          onLocationSaved={() => {
            void dispatch(loadRacks());
            void dispatch(loadInventory({ page: 1, size: 100 }));
          }}
        />
      ) : null}
    </Box>
  );
}

function Stat({ label, value, hint }: { label: string; value: string; hint: string }) {
  return (
    <Box className="min-w-0 max-w-full overflow-hidden rounded-md border border-line bg-paper px-[18px] py-4 shadow-sm">
      <CardLine className="text-xs font-bold tracking-[0.05em] text-muted uppercase">
        {label}
      </CardLine>
      <FitText className="mt-[3px] text-2xl font-extrabold tracking-[-0.03em] text-dark">
        {value}
      </FitText>
      <CardLine className="mt-auto border-t border-line pt-[9px] text-xs text-muted">
        {hint}
      </CardLine>
    </Box>
  );
}

function rackProducts(placed: RackPage["products"], stock: InventoryProduct[]): InventoryProduct[] {
  const rows = placed ?? [];
  if (rows.length === 0) return stock;
  const full = new Map(stock.map((product) => [product.productId, product]));
  const located = rows.map((row) => {
    const productId = row.productId ?? row.id ?? "";
    return (
      full.get(productId) ?? {
        productId,
        name: row.name,
        marketer: null,
        composition: null,
        form: null,
        pack: null,
        type: null,
        reorderLevel: 0,
        rack: row.rack,
        rackAlt: null,
        batches: [],
      }
    );
  });
  const seen = new Set(located.map((product) => product.productId));
  const unassigned = stock.filter(
    (product) => !product.rack?.trim() && !seen.has(product.productId),
  );
  return [...located, ...unassigned];
}

function download(csv: string) {
  const blob = new Blob([`\uFEFF${csv}`], { type: "text/csv;charset=utf-8;" });
  const url = URL.createObjectURL(blob);
  const link = document.createElement("a");
  link.href = url;
  link.download = "rack-audit.csv";
  link.click();
  URL.revokeObjectURL(url);
}
