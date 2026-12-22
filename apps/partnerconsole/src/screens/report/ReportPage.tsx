import { useEffect, useState } from "react";
import { Link, useParams } from "react-router-dom";
import { Box, Button, DataTable, Input, Text } from "@medmate/ui";
import { DateRangePicker } from "@/components/molecules/DateRangePicker/DateRangePicker";
import { FilterBar, FilterSelect, SearchField } from "@/components/molecules/FilterBar/FilterBar";
import { StatStrip } from "@/components/molecules/StatStrip/StatStrip";
import { IconChart, IconDoc, IconPrint } from "@/components/atoms/Icon";

import { PageBar } from "@/components/molecules/PageBar";
import { useTableQuery } from "@/libs/hooks/useTableQuery";
import { cn } from "@/libs/utils/className";
import { asyncView } from "@/libs/types/asyncState";
import { problemMessage } from "@/libs/utils/problemMessage";
import { usePageChrome } from "@/components/organisms/PageChrome/PageChromeContext";
import { useAppDispatch, useAppSelector } from "@/store/hooks";
import { useAuthState } from "@/store/slices/auth";
import { REPORT_CATALOG } from "@/libs/utils/reportsUtils/catalog";
import {
  REPORT_PRESETS,
  SNAPSHOT_REPORTS,
  canExportReports,
  downloadFile,
  kolkataDate,
  reportCell,
  reportRange,
  type ReportCell,
  type ReportPreset,
} from "@/libs/utils/reportsUtils/model";
import {
  exportReportRequest,
  loadReport,
  selectReport,
  selectReportExport,
} from "@/store/slices/reports";

export function ReportPage() {
  const { reportId = "" } = useParams();
  const meta = REPORT_CATALOG.find((report) => report.id === reportId);
  const { session } = useAuthState();
  const canExport = canExportReports(session?.account.pharmacyRole, session?.account.permissions);
  const snapshot = SNAPSHOT_REPORTS.has(reportId);
  const today = kolkataDate(new Date());
  const [preset, setPreset] = useState<ReportPreset>("month");
  const [customFrom, setCustomFrom] = useState("");
  const [customTo, setCustomTo] = useState("");
  const [rowQuery, setRowQuery] = useTableQuery(`report:${reportId}`);
  const [rowPage, setRowPage] = useState(1);
  const [channel, setChannel] = useState("");
  const [tender, setTender] = useState("");
  const [productId, setProductId] = useState("");
  const [party, setParty] = useState("");
  const dispatch = useAppDispatch();
  const range = snapshot ? null : reportRange(preset, today, customFrom, customTo);
  const filters = {
    ...(channel ? { channel } : {}),
    ...(tender ? { tender } : {}),
    ...(productId.trim() ? { productId: productId.trim() } : {}),
    ...(party.trim() ? { party: party.trim() } : {}),
  };
  const report = asyncView(useAppSelector(selectReport));
  const exported = asyncView(useAppSelector(selectReportExport));
  useEffect(() => {
    const next = snapshot ? null : reportRange(preset, today, customFrom, customTo);
    if (!meta || (!snapshot && !next)) return;
    void dispatch(
      loadReport({
        id: reportId,
        ...(next ?? {}),
        ...(channel ? { channel } : {}),
        ...(tender ? { tender } : {}),
        ...(productId.trim() ? { productId: productId.trim() } : {}),
        ...(party.trim() ? { party: party.trim() } : {}),
      }),
    );
  }, [
    channel,
    customFrom,
    customTo,
    dispatch,
    meta,
    party,
    preset,
    productId,
    reportId,
    snapshot,
    tender,
    today,
  ]);
  usePageChrome(meta?.name, meta ? "Report" : undefined);

  if (!meta) {
    return <Text className="text-sm text-muted">This report is not available.</Text>;
  }

  const body = report.data;
  const columns = body?.columns ?? [];
  const matched = (body?.rows ?? []).filter((row) => {
    const needle = rowQuery.trim().toLowerCase();
    if (!needle) return true;
    return row.some((cell) => String(cell).toLowerCase().includes(needle));
  });
  const pageSize = 25;
  const rows = matched.slice((rowPage - 1) * pageSize, rowPage * pageSize);
  const printed = matched;

  return (
    <Box className="print-area mx-auto max-w-[1680px]">
      <FilterBar label="Report range" className="print:hidden">
        <Button variant="ghost" asChild>
          <Link to="/reports">← All reports</Link>
        </Button>
        {snapshot ? null : (
          <DateRangePicker
            value={preset}
            from={customFrom || range?.from || ""}
            to={customTo || range?.to || ""}
            choices={REPORT_PRESETS.map((item) => {
              if (item.key === "custom") return item;
              const next = reportRange(item.key, today) as { from: string; to: string };
              return { ...item, from: next.from, to: next.to };
            })}
            onChoice={(next) => {
              setPreset(next as ReportPreset);
              setRowPage(1);
            }}
            onFrom={setCustomFrom}
            onTo={setCustomTo}
          />
        )}
        <FilterSelect
          aria-label="Channel"
          value={channel}
          onChange={(event) => {
            setChannel(event.target.value);
            setRowPage(1);
          }}
        >
          <option value="">All channels</option>
          <option value="retail">Retail</option>
          <option value="hospital">Hospital</option>
        </FilterSelect>
        <FilterSelect
          aria-label="Tender"
          value={tender}
          onChange={(event) => {
            setTender(event.target.value);
            setRowPage(1);
          }}
        >
          <option value="">All tenders</option>
          <option value="cash">Cash</option>
          <option value="upi">UPI</option>
          <option value="card">Card</option>
          <option value="cod">COD</option>
          <option value="udhaar">Udhaar</option>
          <option value="return">Return</option>
        </FilterSelect>
        <Input
          aria-label="Item"
          className="h-9 w-28"
          placeholder="Item id"
          value={productId}
          onChange={(event) => {
            setProductId(event.target.value);
            setRowPage(1);
          }}
        />
        <Input
          aria-label="Party"
          className="h-9 w-28"
          placeholder="Party"
          value={party}
          onChange={(event) => {
            setParty(event.target.value);
            setRowPage(1);
          }}
        />
        <Box className="flex-1" />
        {canExport ? (
          <>
            <Button
              type="button"
              variant="ghost"
              disabled={!matched.length || exported.isFetching}
              onClick={() => void download()}
            >
              <IconDoc size={14} /> Excel
            </Button>
            <Button
              type="button"
              variant="ghost"
              disabled={!matched.length}
              onClick={() => window.print()}
            >
              <IconPrint size={16} /> PDF
            </Button>
          </>
        ) : null}
      </FilterBar>
      <Box className="mb-1.5 flex items-baseline gap-2.5">
        <Text className="text-xl font-extrabold">{meta.name}</Text>
        {body ? (
          <Text
            className="inline-flex items-center gap-1 rounded-full bg-wash px-[9px] py-[3px] text-xs font-bold whitespace-nowrap text-mid"
            as="span"
          >
            <Box className="inline-block h-1.5 w-1.5 shrink-0 rounded-full bg-current" />
            {body.label}
          </Text>
        ) : null}
      </Box>
      <Text className="mb-2 text-13 text-muted">
        {meta.desc}
        {body ? ` · ${matched.length} rows` : ""}
      </Text>
      {body?.firm ? (
        <Text className="mb-2 text-13 text-ink">
          {[
            body.firm.name,
            body.firm.gstin ? `GSTIN ${body.firm.gstin}` : null,
            body.firm.pan ? `PAN ${body.firm.pan}` : null,
            body.firm.drugLicenceNo ? `DL ${body.firm.drugLicenceNo}` : null,
            body.firm.address,
          ]
            .filter(Boolean)
            .join(" · ")}
        </Text>
      ) : null}
      {body?.disclaimer ? <Text className="mb-3 text-xs text-muted">{body.disclaimer}</Text> : null}
      {body?.kpis && body.kpis.length > 0 ? (
        <StatStrip
          items={body.kpis.map((kpi) => ({
            label: kpi.label,
            value: kpi.money ? reportCell(kpi.value, true) : kpi.value,
          }))}
        />
      ) : null}
      {body ? (
        <FilterBar label="Report rows" className="print:hidden">
          <SearchField
            label="Search report rows"
            placeholder="Search these rows…"
            value={rowQuery}
            onChange={(value) => {
              setRowQuery(value);
              setRowPage(1);
            }}
          />
        </FilterBar>
      ) : null}
      {report.isLoading ? <Text className="text-13 text-muted">Loading report…</Text> : null}
      {report.isError ? (
        <Text className="text-13 text-rose">
          {problemMessage(report.error, "Report could not be loaded.")}
        </Text>
      ) : null}
      {body ? (
        <>
          <Box className="print:hidden">
            <DataTable
              rows={rows.map((cells, index) => ({ index, cells }))}
              rowKey={(row) => String(row.index)}
              empty={
                <Box className="px-5 py-9 text-center text-muted">
                  <Box className="mx-auto mb-3 grid h-11 w-11 place-items-center rounded-xl bg-wash text-mid">
                    <IconChart size={30} />
                  </Box>
                  <Text>
                    {body.rows.length > 0
                      ? "No rows match this search."
                      : (body.note ?? "No data for this period.")}
                  </Text>
                </Box>
              }
              footer={
                body.totals && rows.length > 0 ? (
                  <tr>
                    {body.totals.map((cell, index) => (
                      <td
                        key={columns[index]?.key ?? index}
                        className={cn(
                          "border-t-2 border-t-line-2 bg-wash-2 px-3.5 py-[11px] font-extrabold text-ink",
                          (columns[index]?.money || columns[index]?.num) &&
                            "text-right tabular-nums",
                          columns[index]?.money && "whitespace-nowrap",
                          columns[index]?.money && negativeAmount(cell) && "text-rose",
                        )}
                      >
                        {reportCell(cell as ReportCell, columns[index]?.money === true)}
                      </td>
                    ))}
                  </tr>
                ) : null
              }
              columns={columns.map((column, cellIndex) => ({
                key: column.key,
                header: column.label,
                align: column.money || column.num ? ("right" as const) : ("left" as const),
                cellClassName: (row: { index: number; cells: ReportCell[] }) =>
                  cn(
                    cellIndex === 0 && "font-bold text-ink",
                    (column.money || column.num) && "font-semibold text-ink tabular-nums",
                    column.money && "whitespace-nowrap",
                    column.money && negativeAmount(row.cells[cellIndex]) && "text-rose",
                  ),
                render: (row: { index: number; cells: ReportCell[] }) =>
                  reportCell(row.cells[cellIndex], column.money === true),
              }))}
            />
            {matched.length > pageSize ? (
              <PageBar page={rowPage} size={pageSize} total={matched.length} onPage={setRowPage} />
            ) : null}
          </Box>
          <Box hidden className="print:block">
            <DataTable
              rows={printed.map((cells, index) => ({ index, cells }))}
              rowKey={(row) => String(row.index)}
              empty={<Text>No data for this period.</Text>}
              footer={
                body.totals && printed.length > 0 ? (
                  <tr>
                    {body.totals.map((cell, index) => (
                      <td key={columns[index]?.key ?? index}>
                        {reportCell(cell as ReportCell, columns[index]?.money === true)}
                      </td>
                    ))}
                  </tr>
                ) : null
              }
              columns={columns.map((column, cellIndex) => ({
                key: column.key,
                header: column.label,
                align: column.money || column.num ? ("right" as const) : ("left" as const),
                render: (row: { index: number; cells: ReportCell[] }) =>
                  reportCell(row.cells[cellIndex], column.money === true),
              }))}
            />
          </Box>
        </>
      ) : null}
      {body?.note && rows.length > 0 ? (
        <Text className="mt-2.5 text-xs text-muted">ⓘ {body.note}</Text>
      ) : null}
    </Box>
  );

  async function download() {
    if (!range && !snapshot) return;
    const csv = await dispatch(
      exportReportRequest({ id: reportId, ...(range ?? {}), ...filters }),
    ).unwrap();
    const stamp = range ? `${range.from}_${range.to}` : "as-of-today";
    downloadFile(`${reportId}-${stamp}.csv`, csv, "text/csv");
  }
}

function negativeAmount(value: ReportCell) {
  const text = String(value).trim();
  return text.startsWith("-") || (text.startsWith("(") && text.endsWith(")"));
}
