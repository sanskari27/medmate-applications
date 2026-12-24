import { Button, Text } from "@medmate/ui";

/** The page control of a list. `total` is the true number of rows, not the rows on this page. */
export function PageBar({
  page,
  size,
  total,
  onPage,
}: {
  page: number;
  size: number;
  total: number;
  onPage: (page: number) => void;
}) {
  const pages = Math.max(1, Math.ceil(total / Math.max(size, 1)));
  // Past the end the list says so itself, and offers page 1.
  if (pages === 1 || page > pages) return null;
  return (
    <nav
      aria-label="Pages"
      className="flex flex-wrap items-center justify-between gap-3 border-t border-line px-4 py-2.5"
    >
      <Text className="text-[13px] tabular-nums text-muted">
        {`${(page - 1) * size + 1}–${Math.min(page * size, total)} of ${total}`}
      </Text>
      <div className="flex items-center gap-2">
        <Button
          type="button"
          size="sm"
          variant="ghost"
          disabled={page <= 1}
          onClick={() => onPage(page - 1)}
        >
          Previous
        </Button>
        <Text as="span" className="text-[13px] tabular-nums text-muted">
          {`Page ${page} of ${pages}`}
        </Text>
        <Button
          type="button"
          size="sm"
          variant="ghost"
          disabled={page >= pages}
          onClick={() => onPage(page + 1)}
        >
          Next
        </Button>
      </div>
    </nav>
  );
}
