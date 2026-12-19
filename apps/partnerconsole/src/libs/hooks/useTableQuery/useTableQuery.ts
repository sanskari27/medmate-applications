import { useState } from "react";

const PREFIX = "medmate.tableQuery:";

export function useTableQuery(key: string) {
  const storageKey = PREFIX + key;
  const [query, setQueryState] = useState(() => sessionStorage.getItem(storageKey) ?? "");

  function setQuery(next: string) {
    setQueryState(next);
    if (next) sessionStorage.setItem(storageKey, next);
    else sessionStorage.removeItem(storageKey);
  }

  return [query, setQuery] as const;
}
