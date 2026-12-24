import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { Box, Button, DataTable, Text } from "@medmate/ui";
import { DateRangePicker } from "@/components/molecules/DateRangePicker/DateRangePicker";
import { FilterBar } from "@/components/molecules/FilterBar/FilterBar";
import { StatStrip } from "@/components/molecules/StatStrip/StatStrip";
import { usePageChrome } from "@/components/organisms/PageChrome/PageChromeContext";
import { asyncView } from "@/libs/types/asyncState";
import { displayDate } from "@/libs/utils/dateUtils";
import { inr } from "@/libs/utils/moneyUtils";
import { shortOrderId } from "@/libs/utils/onlineOrdersUtils/model";
import { problemMessage } from "@/libs/utils/problemMessage";
import {
  REPORT_PRESETS,
  downloadFile,
  kolkataDate,
  reportRange,
  takenOff,
  type PayoutStatement,
  type ReportPreset,
} from "@/libs/utils/reportsUtils/model";
import { useAppDispatch, useAppSelector } from "@/store/hooks";
import { exportStatementRequest, loadStatement, selectStatement } from "@/store/slices/reports";

type Movement = PayoutStatement["movements"][number];

const WHAT = {
  order: "Order delivered",
  return: "Goods returned",
  manual: "Correction by MedMate",
  payment: "Paid to you",
  payment_failed: "Payment came back",
};

const PARTS = [
  ["goods", "Sale"],
  ["discount", "Your discount"],
  ["returned", "Returned"],
  ["commission", "Commission"],
  ["correction", "Correction"],
  ["amount", "Amount"],
] as const;

const TAKEN_OFF = new Set(["discount", "returned", "commission"]);

export function StatementPage() {
  const dispatch = useAppDispatch();
  const view = asyncView(useAppSelector(selectStatement));
  const today = kolkataDate(new Date());
  const [preset, setPreset] = useState<ReportPreset>("month");
  const [customFrom, setCustomFrom] = useState("");
  const [customTo, setCustomTo] = useState("");
  const [downloadError, setDownloadError] = useState("");
  const range = reportRange(preset, today, customFrom, customTo);
  const from = range?.from;
  const to = range?.to;
  usePageChrome("Account statement", "What MedMate owes you, line by line");
  useEffect(() => {
    if (!from || !to) return;
    setDownloadError("");
    void dispatch(loadStatement({ from, to }));
  }, [dispatch, from, to]);
  const data = view.data;
  // never print or download the figures of another period than the one chosen
  const current = data && data.from === from && data.to === to && !view.isError ? data : null;

  async function download(period: PayoutStatement) {
    setDownloadError("");
    const query = { from: period.from, to: period.to };
    const result = await dispatch(exportStatementRequest(query));
    if (exportStatementRequest.fulfilled.match(result)) {
      downloadFile(`statement-${query.from}_${query.to}.csv`, result.payload, "text/csv");
    } else {
      setDownloadError(result.payload as string);
    }
  }

  return (
    <Box className="print-area print-flow mx-auto max-w-[1680px]">
      {/* Only this page prints wide. The bills keep their own paper. */}
      <style>{"@media print { @page { size: A4 landscape; } }"}</style>
      <FilterBar label="Statement period" className="print:hidden">
        <Button variant="ghost" asChild>
          <Link to="/reports/payouts">← Payouts</Link>
        </Button>
        <DateRangePicker
          value={preset}
          from={from ?? customFrom}
          to={to ?? customTo}
          choices={REPORT_PRESETS.map((item) =>
            item.key === "custom" ? item : { ...item, ...reportRange(item.key, today) },
          )}
          onChoice={(next) => setPreset(next as ReportPreset)}
          onFrom={setCustomFrom}
          onTo={setCustomTo}
        />
        <Box className="flex-1" />
        <Button
          type="button"
          variant="ghost"
          disabled={!current}
          onClick={() => void download(current as PayoutStatement)}
        >
          Download CSV
        </Button>
        <Button type="button" variant="ghost" disabled={!current} onClick={() => window.print()}>
          Print
        </Button>
      </FilterBar>
      {view.isError ? (
        <Text className="mb-3 text-13 font-bold text-rose" role="alert">
          {problemMessage(view.error, "Could not load the statement")}
        </Text>
      ) : null}
      {downloadError ? (
        <Text className="mb-3 text-13 font-bold text-rose" role="alert">
          {downloadError}
        </Text>
      ) : null}
      {view.isLoading ? <Text className="text-sm text-muted">Loading the statement</Text> : null}
      {range ? null : (
        <Text className="text-sm text-muted">Choose the first and the last day.</Text>
      )}
      {current ? (
        <>
          <Text className="mb-2 font-bold">
            {`${current.pharmacy}: ${displayDate(current.from)} to ${displayDate(current.to)}`}
          </Text>
          <StatStrip
            items={[
              { label: "Opening balance", value: inr(current.opening), hint: "At the start" },
              { label: "Closing balance", value: inr(current.closing), hint: "At the end" },
            ]}
          />
          <Text className="my-2 text-xs text-muted">
            The balance is what MedMate owes you. A minus amount lowers it. A minus balance means
            you owe MedMate.
          </Text>
          <DataTable
            rows={current.movements}
            rowKey={(row: Movement) => row.id}
            empty="Nothing happened in this period."
            columns={[
              {
                key: "date",
                header: "Date",
                cellClassName: "whitespace-nowrap",
                render: (row: Movement) => displayDate(row.at),
              },
              { key: "what", header: "What happened", render: (row: Movement) => WHAT[row.kind] },
              {
                key: "order",
                header: "Order",
                render: (row: Movement) => (row.orderId ? shortOrderId(row.orderId) : "—"),
              },
              ...PARTS.map(([key, header]) => ({
                key,
                header,
                align: "right" as const,
                cellClassName: "whitespace-nowrap",
                render: (row: Movement) =>
                  inr(TAKEN_OFF.has(key) ? takenOff(row.parts[key]) : row.parts[key]),
              })),
              {
                key: "balance",
                header: "Balance",
                align: "right",
                cellClassName: "whitespace-nowrap font-bold",
                render: (row: Movement) => inr(row.balance),
              },
              {
                key: "reference",
                header: "Bank reference",
                render: (row: Movement) => row.reference ?? "—",
              },
              {
                key: "paidOn",
                header: "Bank date",
                cellClassName: "whitespace-nowrap",
                render: (row: Movement) => (row.paidOn ? displayDate(row.paidOn) : "—"),
              },
            ]}
          />
          <Box className="mt-3 text-13">
            <Text className="font-bold">Taxes</Text>
            {current.taxes.map((tax) => (
              <Text key={tax.name}>
                {`${tax.name}: ${tax.amount === null ? "not worked out yet" : inr(tax.amount)}`}
              </Text>
            ))}
          </Box>
        </>
      ) : null}
    </Box>
  );
}
