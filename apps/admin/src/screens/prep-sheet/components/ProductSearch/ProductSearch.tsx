import { useEffect, useRef, useState, type FormEvent, type KeyboardEvent } from "react";
import { Input } from "@medmate/ui";
import { cn } from "@/libs/utils/className";
import { argKey } from "@/libs/types/asyncState";
import { hitsOf, type CatalogHit } from "@/libs/utils/prep/model";
import { useAppDispatch, useAppSelector } from "@/store";
import { searchPrepCatalog, selectPrepSearch } from "@/store/slices/prep";

/** Adds a catalog product by typing: arrows move, Enter adds, Escape clears. */
export function ProductSearch({
  onAdd,
}: {
  /** Answers false when the product is not added, so the typed text stays. */
  onAdd: (hit: CatalogHit) => boolean;
}) {
  const dispatch = useAppDispatch();
  const search = useAppSelector(selectPrepSearch);
  const [query, setQuery] = useState("");
  const [debounced, setDebounced] = useState("");
  const [highlight, setHighlight] = useState(0);
  const searchRef = useRef<HTMLInputElement>(null);
  // The store still holds the search before until the new one starts and answers.
  const hits = hitsOf(search.key === argKey(debounced) ? search.data : null);
  const waiting = search.status === "loading" || search.asked !== argKey(debounced);
  const open = debounced.length >= 2;

  useEffect(() => {
    if (debounced.length < 2) return;
    void dispatch(searchPrepCatalog(debounced));
  }, [dispatch, debounced]);

  useEffect(() => {
    const timer = window.setTimeout(() => setDebounced(query.trim()), 200);
    return () => window.clearTimeout(timer);
  }, [query]);

  useEffect(() => {
    setHighlight(0);
  }, [debounced, hits.length]);

  useEffect(() => {
    if (!open) return;
    const option = document.getElementById(`prep-hit-${highlight}`);
    if (typeof option?.scrollIntoView === "function") {
      option.scrollIntoView({ block: "nearest" });
    }
  }, [highlight, open]);

  function add(hit: CatalogHit) {
    if (!onAdd(hit)) return;
    setQuery("");
    setDebounced("");
    requestAnimationFrame(() => searchRef.current?.focus());
  }

  function onSearchKey(event: KeyboardEvent<HTMLInputElement>) {
    if (event.nativeEvent.isComposing) return;
    if (!open || hits.length === 0) return;
    if (event.key === "ArrowDown") {
      event.preventDefault();
      setHighlight((index) => (index + 1) % hits.length);
    } else if (event.key === "ArrowUp") {
      event.preventDefault();
      setHighlight((index) => (index - 1 + hits.length) % hits.length);
    } else if (event.key === "Enter") {
      event.preventDefault();
      const hit = hits[highlight] ?? hits[0];
      if (hit) add(hit);
    } else if (event.key === "Escape") {
      setQuery("");
      setDebounced("");
    }
  }

  function searchSubmit(event: FormEvent) {
    event.preventDefault();
    const hit = hits[highlight] ?? hits[0];
    if (hit) add(hit);
  }

  return (
    <search className="rounded-md border border-line bg-paper p-3">
      <form aria-label="Add a product" onSubmit={searchSubmit}>
        <div className="mb-1.5 flex items-baseline justify-between gap-3">
          <label htmlFor="prep-search" className="text-[13px] font-bold">
            Add a product
          </label>
          <span className="text-[12.5px] text-muted">Name, id, or marketer</span>
        </div>
        <div className="relative">
          <Input
            ref={searchRef}
            id="prep-search"
            type="search"
            role="combobox"
            aria-expanded={open}
            aria-controls="prep-search-list"
            aria-autocomplete="list"
            aria-activedescendant={open && hits[highlight] ? `prep-hit-${highlight}` : undefined}
            autoComplete="off"
            autoCorrect="off"
            autoCapitalize="none"
            spellCheck={false}
            enterKeyHint="search"
            placeholder="Search the catalog"
            value={query}
            onChange={(event) => setQuery(event.target.value)}
            onKeyDown={onSearchKey}
          />
          {open ? (
            <div className="absolute inset-x-0 top-full z-30 mt-1.5 overflow-hidden rounded-lg border border-line bg-paper shadow-pop">
              {waiting ? (
                <p
                  className="border-b border-line bg-wash-2 px-3 py-1.5 text-[12.5px] text-muted"
                  role="status"
                >
                  Searching…
                </p>
              ) : null}
              <ul
                id="prep-search-list"
                role="listbox"
                aria-label="Catalog matches"
                className="max-h-72 overflow-y-auto overscroll-contain"
              >
                {!waiting && hits.length === 0 ? (
                  <li className="px-3 py-6 text-center text-[13px] text-muted">
                    {search.error ?? "No products match."}
                  </li>
                ) : null}
                {hits.map((hit, index) => (
                  <li key={`${hit.kind}-${hit.productId}`} role="presentation">
                    <button
                      type="button"
                      id={`prep-hit-${index}`}
                      role="option"
                      aria-selected={index === highlight}
                      className={cn(
                        "grid w-full grid-cols-[auto_minmax(0,1fr)_auto] items-center gap-3 px-3 py-2 text-left hover:bg-wash-2",
                        index === highlight && "bg-wash",
                      )}
                      onMouseDown={(event) => event.preventDefault()}
                      onMouseEnter={() => setHighlight(index)}
                      onClick={() => add(hit)}
                    >
                      <span
                        className={cn(
                          "rounded-full px-1.5 py-0.5 text-[12.5px] font-bold",
                          hit.kind === "drug"
                            ? "bg-paper text-mid ring-1 ring-line"
                            : "bg-teal-bg text-teal",
                        )}
                      >
                        {hit.kind === "drug" ? "Drug" : "FMCG"}
                      </span>
                      <span className="min-w-0">
                        <span className="block truncate text-[13px] font-bold">
                          {hit.productName}
                        </span>
                        <span className="block truncate text-[12.5px] text-muted">
                          {hit.productId}
                          {hit.marketerName ? ` · ${hit.marketerName}` : ""}
                        </span>
                      </span>
                      <span className="text-right">
                        <span className="block text-[12.5px] text-muted">MRP</span>
                        <span className="block text-[13px] tabular-nums">
                          {hit.mrp == null ? "—" : hit.mrp}
                        </span>
                      </span>
                    </button>
                  </li>
                ))}
              </ul>
            </div>
          ) : null}
        </div>
        {query.trim().length === 1 ? (
          <p className="mt-1.5 text-[12.5px] text-muted">Type one more character to search.</p>
        ) : null}
      </form>
    </search>
  );
}
