import { useState, type ReactNode } from "react";
import { Link } from "react-router-dom";
import { useTableQuery } from "@/libs/hooks/useTableQuery";
import { Box, Button, FilterChip, Text } from "@medmate/ui";
import { FilterBar, SearchField } from "@/components/molecules/FilterBar/FilterBar";
import { StatStrip } from "@/components/molecules/StatStrip/StatStrip";

import {
  IconBox,
  IconDoc,
  IconReceipt,
  IconSparkle,
  IconStar,
  IconUsers,
} from "@/components/atoms/Icon";
import {
  COLUMN_LABEL,
  REPORT_CATALOG,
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
      <StatStrip
        items={[
          { label: "Reports", value: String(REPORT_CATALOG.length) },
          {
            label: "CA pack",
            value: String(REPORT_CATALOG.filter((report) => report.audience === "CA").length),
          },
          { label: "Showing", value: String(shown.length) },
        ]}
      />
      <Box className="mb-3 flex flex-wrap items-center justify-between gap-3 px-0.5">
        <Text className="text-13 text-muted">
          Working papers for GST, books, stock, and investigation. They are not for filing. Export
          CSV includes pharmacy GSTIN, period, and the line items a CA can reuse.
        </Text>
        <Button variant="secondary" size="sm" asChild>
          <Link to="/reports/payouts">Payout statement</Link>
        </Button>
      </Box>
      <FilterBar label="Report catalog">
        <SearchField
          label="Find report"
          placeholder="Find report…"
          value={query}
          onChange={setQuery}
        />
        <Box className="flex flex-wrap items-center gap-1.5">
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
      </FilterBar>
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
      className="flex h-auto w-full items-start justify-between gap-2 rounded-[7px] px-0.5 py-[9px] text-left text-sm font-normal text-ink hover:bg-wash-2 hover:px-2 hover:text-green"
    >
      <span>
        <span className="block">{report.name}</span>
        <span className="mt-0.5 block text-xs font-normal text-muted">
          {report.audience} · {report.desc}
        </span>
      </span>
      {report.fav ? (
        <span className="mt-0.5 text-base text-gold">
          <IconStar size={13} />
        </span>
      ) : null}
    </Link>
  );
}
