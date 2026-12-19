import { hintBatch, sellableUnits } from "@/libs/utils/billingUtils/model";
import { locationLabel, type InventoryProduct } from "@/libs/utils/inventoryUtils/model";
import { Box, Button, Text } from "@medmate/ui";
import type { KeyboardEvent, MouseEvent, RefObject } from "react";
import { Link } from "react-router-dom";
import { rupee, shortComposition } from "../../billingView";

export function BillingSearch({
  query,
  highlight,
  results,
  total,
  scanRef,
  onQuery,
  onKeyDown,
  onClear,
  onPick,
}: {
  query: string;
  highlight: number;
  results: InventoryProduct[];
  total: number;
  scanRef: RefObject<HTMLInputElement | null>;
  onQuery: (value: string) => void;
  onKeyDown: (event: KeyboardEvent<HTMLInputElement>) => void;
  onClear: () => void;
  onPick: (product: InventoryProduct) => void;
}) {
  return (
    <Box className="relative shrink-0">
      <Box className="flex items-center gap-2.5 rounded-md border border-line-2 bg-paper px-3 py-2 shadow-sm focus-within:border-mid focus-within:shadow-focus">
        <Text
          as="span"
          className="shrink-0 text-xs font-bold tracking-[0.06em] text-muted uppercase"
        >
          Search
        </Text>
        <input
          id="billing-scan"
          ref={scanRef}
          aria-label="Scan or search"
          placeholder="Product id, name, or composition"
          value={query}
          autoComplete="off"
          spellCheck={false}
          onChange={(event) => onQuery(event.target.value)}
          onKeyDown={onKeyDown}
          className="h-8 min-w-0 flex-1 border-0 bg-transparent py-0 text-sm font-medium text-ink outline-none placeholder:text-faint"
        />
        {query ? (
          <Button type="button" variant="ghost" size="sm" tabIndex={-1} onMouseDown={onClearMouse}>
            Clear
          </Button>
        ) : null}
        <Text
          as="span"
          className="hidden shrink-0 items-center gap-2 border-l border-line pl-3 text-xs text-muted xl:flex"
        >
          <Hint keys="Tab" label="Next" />
          <Hint keys="F3" label="Search" />
          <Hint keys="F2" label="Special" />
          <Hint keys="F4" label="Phone" />
          <Hint keys="Ctrl+Enter" label="Charge" />
        </Text>
      </Box>
      {query.trim().length > 0 && results.length === 0 ? (
        <Box
          role="status"
          className="absolute top-full right-0 left-0 z-20 mt-1.5 rounded-md border border-line bg-paper px-3.5 py-3 text-13 text-muted shadow-pop"
        >
          No medicine matches “{query.trim()}”. Check spelling or add the product in Inventory.
        </Box>
      ) : null}
      {results.length > 0 ? (
        <Box
          role="listbox"
          aria-label="Matches"
          className="absolute top-full right-0 left-0 mt-1.5 max-h-72 overflow-auto rounded-md border border-line bg-paper shadow-pop z-[9999]"
        >
          <Box className="sticky top-0 flex items-center justify-between border-b border-line bg-canvas px-3.5 py-2 text-xs font-bold tracking-wide text-muted uppercase">
            <span>
              {results.length} of {total}
            </span>
            {total > results.length ? (
              <Link
                to={`/inventory?q=${encodeURIComponent(query)}`}
                className="font-bold text-mid normal-case"
              >
                See all in inventory
              </Link>
            ) : (
              <span className="normal-case">↑↓ move · Enter add · Esc close</span>
            )}
          </Box>
          {results.map((product, index) => {
            const hint = hintBatch(product);
            const units = sellableUnits(product);
            const composition = shortComposition(product.composition);
            const rack = locationLabel(product);
            return (
              <button
                key={product.productId}
                type="button"
                tabIndex={-1}
                role="option"
                aria-selected={index === highlight}
                title={composition}
                className={`grid w-full grid-cols-[minmax(0,1fr)_auto] gap-x-3 px-3.5 py-2.5 text-left ${index === highlight ? "border-l-2 border-mid bg-wash" : "border-l-2 border-transparent hover:bg-wash-2"}`}
                onMouseDown={(event) => {
                  event.preventDefault();
                  onPick(product);
                }}
              >
                <span className="flex min-w-0 items-center gap-1.5">
                  <Text as="span" className="text-sm font-bold break-words whitespace-normal">
                    {product.name}
                  </Text>
                  {product.prescriptionRequired === true ? (
                    <Text
                      as="span"
                      className="inline-flex shrink-0 items-center rounded-full bg-amber-bg px-[9px] py-[3px] text-xs font-bold text-gold-d"
                    >
                      RX
                    </Text>
                  ) : product.prescriptionRequired === false ? (
                    <Text
                      as="span"
                      className="inline-flex shrink-0 items-center rounded-full bg-gray-pill px-[9px] py-[3px] text-xs font-bold text-muted"
                    >
                      OTC
                    </Text>
                  ) : null}
                </span>
                <Text as="span" className="text-13 whitespace-nowrap tabular-nums">
                  {hint ? rupee(Number(hint.mrp)) : "—"}
                </Text>
                <Text
                  as="span"
                  className="col-span-2 text-13 break-words whitespace-normal text-muted"
                >
                  {composition} · {product.productId}
                  {rack !== "—" ? (
                    <>
                      {" · "}
                      <Text as="span" className="text-xs">
                        {rack}
                      </Text>
                    </>
                  ) : null}{" "}
                  · {units} in stock
                </Text>
              </button>
            );
          })}
        </Box>
      ) : null}
    </Box>
  );

  function onClearMouse(event: MouseEvent) {
    event.preventDefault();
    onClear();
  }
}

function Hint({ keys, label }: { keys: string; label: string }) {
  return (
    <span className="inline-flex items-center gap-1">
      <kbd className="rounded-sm border border-line-2 bg-canvas px-1.5 py-0.5 text-xs font-semibold text-ink-2">
        {keys}
      </kbd>
      {label}
    </span>
  );
}
