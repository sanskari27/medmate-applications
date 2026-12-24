/**
 * The menu entry of the open page. A record belongs to its list. A filtered view, such as
 * "/orders?status=STUCK", wins from its list only while the address has the same filter.
 */
export function activeNavPath(
  paths: string[],
  pathname: string,
  search: string,
): string | undefined {
  const open = new URLSearchParams(search);
  let best: string | undefined;
  let score = 0;
  for (const path of paths) {
    const [base, query = ""] = path.split("?");
    const wanted = [...new URLSearchParams(query)];
    const fits = query
      ? pathname === base && wanted.every(([key, value]) => open.get(key) === value)
      : pathname === base || pathname.startsWith(`${base}/`);
    if (fits && path.length > score) {
      best = path;
      score = path.length;
    }
  }
  return best;
}
