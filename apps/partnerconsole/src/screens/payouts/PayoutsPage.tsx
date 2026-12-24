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
  takenOff,
  type PayoutPage,
  type ReportPreset,
} from "@/libs/utils/reportsUtils/model";
import { useAppDispatch, useAppSelector } from "@/store/hooks";
import { loadPayouts, selectPayouts } from "@/store/slices/reports";

type PayoutRow = PayoutPage["payouts"][number];

const BANK_STATE = {
  missing: "Missing",
  waiting: "New details are being checked",
  ready: "Ready",
};

function stateLabel(row: PayoutRow) {
  if (row.state === "waiting")
    return <TonePill tone="amber">{`Payable from ${displayDate(row.payableFrom)}`}</TonePill>;
  if (row.state === "held") return <TonePill tone="amber">On hold</TonePill>;
  if (row.state === "due") return <TonePill tone="amber">Ready to be paid</TonePill>;
  if (row.state === "in_payment") return <TonePill tone="amber">Being paid</TonePill>;
  return <TonePill tone="green">Paid</TonePill>;
}

function BankNotice({ bank, onHold }: { bank: PayoutPage["bank"]; onHold: boolean }) {
  return (
    <Box className="mb-3 text-13">
      {onHold ? (
        <Text className="mb-1 font-bold text-rose" role="alert">
          Your payouts are on hold. No money goes out until the hold is lifted. Contact MedMate
          support.
        </Text>
      ) : null}
      <Text className="font-bold">
        {`Bank account for your money: ${BANK_STATE[bank.state]}`}
        {bank.account ? ` (${bank.account.number})` : ""}
      </Text>
      {bank.state !== "ready" || bank.changing ? (
        <Text className="text-rose">
          No money goes out until this is settled. Contact MedMate support to give or change your
          bank details.
        </Text>
      ) : null}
      {bank.state === "missing" ? (
        <Text>
          Have a photo or a PDF ready of a cancelled cheque or a letter from your bank. It must show
          the name of the account holder, the account number and the IFSC.
        </Text>
      ) : null}
    </Box>
  );
}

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
        <Button variant="ghost" asChild>
          <Link to="/reports/payouts/statement">Account statement</Link>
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
          <option value="due">Not paid yet</option>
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
          <BankNotice bank={list.data.bank} onHold={list.data.onHold} />
          <StatStrip
            items={[
              {
                label: "Due to you",
                value: inr(list.data.due),
                hint: list.data.due.startsWith("-")
                  ? "A minus means you owe MedMate. It comes off later payments."
                  : "Everything not yet paid",
              },
              { label: "Orders in this period", value: String(list.data.total) },
            ]}
          />
          <Text className="my-2 text-xs text-muted">
            {`An order can be paid ${list.data.waitDays} days after it is delivered. MedMate pays the MedMate discount, so it is not taken from you. "Changed later" is a return or correction that is settled in another payment.`}
          </Text>
          <DataTable
            rows={list.data.payouts}
            rowKey={(row) => row.id}
            empty="No payouts in this period."
            columns={[
              { key: "order", header: "Order", render: (row) => shortOrderId(row.orderId) },
              {
                key: "delivered",
                header: "Delivered",
                cellClassName: "whitespace-nowrap",
                render: (row) => displayDate(row.deliveredAt),
              },
              {
                key: "state",
                header: "Status",
                cellClassName: "whitespace-nowrap",
                render: stateLabel,
              },
              { key: "goods", header: "Sale", align: "right", render: (row) => inr(row.goods) },
              {
                key: "discount",
                header: "Your discount",
                align: "right",
                render: (row) => inr(takenOff(row.discount)),
              },
              {
                key: "returned",
                header: "Returned",
                align: "right",
                render: (row) => inr(takenOff(row.returned)),
              },
              {
                key: "commission",
                header: "Commission",
                align: "right",
                render: (row) => inr(takenOff(row.commission)),
              },
              {
                key: "correction",
                header: "Correction",
                align: "right",
                render: (row) => inr(row.correction),
              },
              {
                key: "net",
                header: "Payout",
                align: "right",
                cellClassName: "font-bold",
                render: (row) => inr(row.net),
              },
              {
                key: "later",
                header: "Changed later",
                align: "right",
                render: (row) => inr(row.later),
              },
              {
                key: "medmate",
                header: "MedMate discount",
                align: "right",
                render: (row) => inr(row.medmateDiscount),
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
