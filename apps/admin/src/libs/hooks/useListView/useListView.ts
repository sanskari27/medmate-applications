import { useSearchParams } from "react-router-dom";

export type ListView<Filters extends Record<string, string> = Record<string, string>> = {
  filters: Filters;
  page: number;
  /** True when a filter differs from its default. The `apart` keys do not count. */
  changed: boolean;
  /** Sets filters and goes back to page 1. Send all changes of one event in one call. */
  set: (patch: Partial<Filters>) => void;
  setPage: (page: number) => void;
  /** Puts the filters back to their defaults. The `apart` keys stay. */
  clear: () => void;
};

/**
 * Keeps the filters, the sort and the page of a list in the page address, so that Back and a
 * shared address show the same list. The defaults name every key and stay out of the address.
 * `apart` names what is not a filter: the main tab, the sort, the rows per page.
 */
export function useListView<Filters extends Record<string, string>>(
  defaults: Filters,
  apart: readonly (keyof Filters & string)[] = [],
): ListView<Filters> {
  const [params, setParams] = useSearchParams();
  const keys = Object.keys(defaults);
  const filters = Object.fromEntries(
    keys.map((key) => [key, params.get(key) ?? defaults[key]]),
  ) as Filters;
  const cleared = Object.fromEntries(
    Object.entries(defaults).filter(([key]) => !apart.includes(key)),
  );
  const asked = Number(params.get("page"));

  function write(next: Record<string, string | undefined>) {
    setParams(
      (current) => {
        const out = new URLSearchParams(current);
        for (const [key, value] of Object.entries(next)) {
          if (value === undefined || value === defaults[key]) out.delete(key);
          else out.set(key, value);
        }
        return out;
      },
      { replace: true },
    );
  }

  return {
    filters,
    page: Number.isInteger(asked) && asked > 0 ? asked : 1,
    changed: Object.keys(cleared).some((key) => filters[key] !== defaults[key]),
    set: (patch) => write({ ...patch, page: undefined }),
    setPage: (page) => write({ page: page > 1 ? String(page) : undefined }),
    clear: () => write({ ...cleared, page: undefined }),
  };
}
