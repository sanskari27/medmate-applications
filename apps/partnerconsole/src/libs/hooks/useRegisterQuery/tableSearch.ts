const PREFIX = "medmate.tableSearch:";
const SKIP = ["id", "new"];

export function tablePath(pathname: string) {
  if (/^\/sales\/[^/]+$/.test(pathname)) return "/sales";
  if (/^\/purchases\/[^/]+$/.test(pathname)) return "/purchases";
  return pathname;
}

export function persistableSearch(params: URLSearchParams) {
  const next = new URLSearchParams(params);
  for (const key of SKIP) next.delete(key);
  return next.toString();
}

export function readTableSearch(pathname: string) {
  return sessionStorage.getItem(PREFIX + tablePath(pathname)) ?? "";
}

export function writeTableSearch(pathname: string, params: URLSearchParams) {
  const key = PREFIX + tablePath(pathname);
  const value = persistableSearch(params);
  if (value) sessionStorage.setItem(key, value);
  else sessionStorage.removeItem(key);
}

export function rememberedHref(path: string) {
  const saved = readTableSearch(path);
  return saved ? `${path}?${saved}` : path;
}
