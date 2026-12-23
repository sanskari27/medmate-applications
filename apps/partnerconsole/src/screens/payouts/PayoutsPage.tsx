import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { Box, Button, DataTable, Text } from "@medmate/ui";
import { DateRangePicker } from "@/components/molecules/DateRangePicker/DateRangePicker";
import { FilterBar, FilterSelect } from "@/components/molecules/FilterBar/FilterBar";
import { PageBar } from "@/components/molecules/PageBar";
import { StatStrip } from "@/components/molecules/StatStrip/StatStrip";
import { TonePill } from "@/components/molecules/TonePill/TonePill";
import { usePageChrome } from "@/components/organisms/PageChrome/PageChromeContext";
import { asyncView } from "@/libs/types/asyncState";
import { displayDate } from "@/libs/utils/dateUtils";
import { inr } from "@/libs/utils/moneyUtils";
import { shortOrderId } from "@/libs/utils/onlineOrdersUtils/model";
import { problemMessage } from "@/libs/utils/problemMessage";
import {
  REPORT_PRESETS,
  kolkataDate,
  reportRange,
  type ReportPreset,
} from "@/libs/utils/reportsUtils/model";
import { useAppDispatch, useAppSelector } from "@/store/hooks";
import { loadPayouts, selectPayouts } from "@/store/slices/reports";

export function PayoutsPage() {
  const dispatch = useAppDispatch();
  const list = asyncView(useAppSelector(selectPayouts));
  const today = kolkataDate(new Date());
  const [preset, setPreset] = useState<ReportPreset>("month");
  const [customFrom, setCustomFrom] = useState("");
  const [customTo, setCustomTo] = useState("");
  const [status, setStatus] = useState("");
  const [page, setPage] = useState(1);
  const range = reportRange(preset, today, customFrom, customTo);
  const from = range?.from;
  const to = range?.to;
  usePageChrome("Payout statement", "Money for your online orders");
  useEffect(() => {
    if (!from || !to) return;
    void dispatch(loadPayouts({ status: status || undefined, from, to, page, size: 25 }));
  }, [dispatch, from, page, status, to]);

  return (
    <Box className="mx-auto max-w-[1680px]">
      <FilterBar label="Payout filters">
        <Button variant="ghost" asChild>
          <Link to="/reports">← All reports</Link>
        </Button>
        <DateRangePicker
          value={preset}
          from={from ?? customFrom}
          to={to ?? customTo}
          choices={REPORT_PRESETS.map((item) =>
            item.key === "custom" ? item : { ...item, ...reportRange(item.key, today) },
          )}
          onChoice={(next) => {
            setPreset(next as ReportPreset);
            setPage(1);
          }}
          onFrom={setCustomFrom}
          onTo={setCustomTo}
        />
        <FilterSelect
          aria-label="Payout status"
          value={status}
          onChange={(event) => {
            setStatus(event.target.value);
            setPage(1);
          }}
        >
          <option value="">All payouts</option>
          <option value="due">Due</option>
          <option value="paid">Paid</option>
        </FilterSelect>
      </FilterBar>
      {list.isError ? (
        <Text className="mb-3 text-13 font-bold text-rose" role="alert">
          {problemMessage(list.error, "Could not load payouts")}
        </Text>
      ) : null}
      {list.isLoading ? <Text className="text-sm text-muted">Loading payouts</Text> : null}
      {list.data ? (
        <>
          <StatStrip
            items={[
              { label: "Due to you", value: inr(list.data.due), hint: "All unpaid orders" },
              { label: "Orders in this period", value: String(list.data.total) },
            ]}
          />
          <DataTable
            rows={list.data.payouts}
            rowKey={(row) => row.id}
            empty="No payouts in this period."
            columns={[
              { key: "order", header: "Order", render: (row) => shortOrderId(row.orderId) },
              {
                key: "delivered",
                header: "Delivered",
                render: (row) => displayDate(row.deliveredAt),
              },
              { key: "gross", header: "Sale", align: "right", render: (row) => inr(row.gross) },
              {
                key: "returned",
                header: "Returned",
                align: "right",
                render: (row) => inr(row.returned),
              },
              {
                key: "commission",
                header: "Commission",
                align: "right",
                render: (row) => inr(row.commission),
              },
              {
                key: "net",
                header: "Payout",
                align: "right",
                cellClassName: "font-bold",
                render: (row) => inr(row.net),
              },
              {
                key: "status",
                header: "Status",
                render: (row) =>
                  row.status === "paid" ? (
                    <TonePill tone="green">Paid</TonePill>
                  ) : (
                    <TonePill tone="amber">Due</TonePill>
                  ),
              },
              {
                key: "paid",
                header: "Paid on",
                render: (row) => (row.paidAt ? displayDate(row.paidAt) : "—"),
              },
              { key: "reference", header: "Reference", render: (row) => row.reference ?? "—" },
            ]}
          />
          <PageBar page={page} size={25} total={list.data.total} onPage={setPage} />
        </>
      ) : null}
    </Box>
  );
}
