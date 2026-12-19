import { useState, type ChangeEvent, type ReactNode } from "react";
import { Link } from "react-router-dom";
import { useTableQuery } from "@/libs/hooks/useTableQuery";
import { Box, FilterChip, Input, Text } from "@medmate/ui";

import {
  IconBox,
  IconDoc,
  IconReceipt,
  IconSearch,
  IconSparkle,
  IconStar,
  IconUsers,
} from "@/components/atoms/Icon";
import {
  COLUMN_LABEL,
  REPORT_COLUMNS,
  REPORT_FILTERS,
  columnReports,
  matchingReports,
  type ReportCat,
  type ReportFilter,
  type ReportMeta,
} from "@/libs/utils/reportsUtils/catalog";

const COLUMN_ICON: Record<ReportCat, ReactNode> = {
  favourite: <IconSparkle size={15} />,
  gst: <IconReceipt size={15} />,
  transaction: <IconDoc size={15} />,
  item: <IconBox size={15} />,
  party: <IconUsers size={15} />,
};

export function ReportsPage() {
  const [query, setQuery] = useTableQuery("reports");
  const [filter, setFilter] = useState<ReportFilter | null>(null);
  const shown = matchingReports(query, filter);
  const searching = query.trim().length > 0;

  function chooseFilter(next: ReportFilter) {
    setFilter((current) => (current === next ? null : next));
  }

  return (
    <Box className="mx-auto max-w-[1680px]">
      <Box className="mb-4 flex flex-wrap items-center gap-2.5">
        <Box className="flex flex-wrap items-center gap-1.5">
          <Text
            className="mr-0.5 text-xs font-bold tracking-[0.07em] text-muted uppercase"
            as="span"
          >
            Filter by
          </Text>
          {REPORT_FILTERS.map((name) => (
            <FilterChip
              key={name}
              pressed={filter === name}
              className="h-auto px-3.5 py-[7px] max-[767px]:min-h-10"
              onClick={() => chooseFilter(name)}
            >
              {name}
            </FilterChip>
          ))}
        </Box>
        <Box className="flex-1" />
        <Box className="flex max-w-[360px] min-w-[240px] flex-1 items-center gap-2 rounded-sm border border-line-2 bg-paper px-3 py-2">
          <Text className="text-green" as="span">
            <IconSearch size={17} />
          </Text>
          <Input
            variant="plain"
            aria-label="Find report"
            placeholder="Find report…"
            value={query}
            onChange={(event: ChangeEvent<HTMLInputElement>) => setQuery(event.target.value)}
          />
        </Box>
      </Box>
      {searching && shown.length === 0 ? (
        <Text className="px-0.5 py-2 text-13 text-muted">No matches</Text>
      ) : (
        <Box className="grid grid-cols-3 gap-x-[38px] max-[1099px]:grid-cols-2 max-[767px]:grid-cols-1">
          {REPORT_COLUMNS.map((cat) => {
            const items = columnReports(shown, cat);
            if (searching && items.length === 0) return null;
            return (
              <Box key={cat} className="border-t border-line pt-1.5">
                <Box className="flex items-center gap-[7px] px-0.5 pt-3 pb-2 text-sm font-extrabold text-muted">
                  {COLUMN_ICON[cat]} {COLUMN_LABEL[cat]}
                </Box>
                {items.map((report) => (
                  <ReportCard key={report.id} report={report} />
                ))}
                {items.length === 0 ? (
                  <Text className="px-0.5 py-2 text-13 text-muted">No matches</Text>
                ) : null}
              </Box>
            );
          })}
        </Box>
      )}
    </Box>
  );
}

function ReportCard({ report }: { report: ReportMeta }) {
  return (
    <Link
      to={`/reports/${report.id}`}
      className="flex h-auto w-full items-center justify-between rounded-[7px] px-0.5 py-[9px] text-left text-sm font-normal text-ink hover:bg-wash-2 hover:px-2 hover:text-green"
    >
      <span>{report.name}</span>
      {report.fav ? (
        <span className="text-base text-gold">
          <IconStar size={13} />
        </span>
      ) : null}
    </Link>
  );
}
