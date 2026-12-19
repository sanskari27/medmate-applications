import { useEffect, useLayoutEffect, useRef } from "react";
import { useLocation, useSearchParams } from "react-router-dom";
import { readTableSearch, writeTableSearch } from "./tableSearch";

export type RegisterPatch = Record<string, string | number | null>;

export function useRegisterQuery() {
  const [params, setParams] = useSearchParams();
  const { pathname } = useLocation();
  const boot = useRef<{ path: string; restore: string | null } | null>(null);
  if (!boot.current || boot.current.path !== pathname) {
    const saved = readTableSearch(pathname);
    const empty = [...params.keys()].length === 0;
    boot.current = { path: pathname, restore: empty && saved ? saved : null };
  }
  const view = boot.current.restore ? new URLSearchParams(boot.current.restore) : params;
  const pageRaw = Number(view.get("page") ?? "1");
  const page = Number.isInteger(pageRaw) && pageRaw >= 1 ? pageRaw : 1;

  useLayoutEffect(() => {
    if (!boot.current?.restore) return;
    setParams(boot.current.restore, { replace: true });
  }, [pathname, setParams]);

  useEffect(() => {
    const restore = boot.current?.restore;
    if (restore) {
      if (params.toString() !== restore) return;
      boot.current!.restore = null;
    }
    writeTableSearch(pathname, params);
  }, [params, pathname]);

  function setQuery(patch: RegisterPatch, options?: { keepPage?: boolean }) {
    setParams(
      (current) => {
        const next = new URLSearchParams(current);
        const touchesPage = Object.prototype.hasOwnProperty.call(patch, "page");
        for (const [key, value] of Object.entries(patch)) {
          const empty =
            value === null || value === "" || (key === "page" && (value === 1 || value === "1"));
          if (empty) next.delete(key);
          else next.set(key, String(value));
        }
        if (!options?.keepPage && !touchesPage) next.delete("page");
        return next;
      },
      { replace: true },
    );
  }

  return {
    q: view.get("q") ?? "",
    from: view.get("from") ?? "",
    to: view.get("to") ?? "",
    page,
    get: (key: string) => view.get(key) ?? "",
    setQuery,
  };
}
