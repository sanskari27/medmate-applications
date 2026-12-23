import { useEffect, useRef, useState } from "react";
import { Link, useNavigate, useParams } from "react-router-dom";
import { Box, Button, DataTable, Stack, Text } from "@medmate/ui";
import { NameCell, TonePill } from "@/components/molecules/TonePill/TonePill";

import {
  DateRangePicker,
  matchDateRange,
} from "@/components/molecules/DateRangePicker/DateRangePicker";
import { FilterBar, FilterSelect, SearchField } from "@/components/molecules/FilterBar/FilterBar";
import { StatStrip } from "@/components/molecules/StatStrip/StatStrip";
import { PageBar } from "@/components/molecules/PageBar";
import { useDebounced } from "@/libs/hooks/useDebounced";
import { kolkataDay } from "@/libs/utils/dateUtils";
import { expenseRange } from "@/libs/utils/expensesUtils/model";
import { displayPhone } from "@/libs/utils/phoneUtils";
import { useRegisterQuery } from "@/libs/hooks/useRegisterQuery";
import { asyncView } from "@/libs/types/asyncState";
import { actionError, problemMessage } from "@/libs/utils/problemMessage";
import { usePageChrome, usePageExport } from "@/components/organisms/PageChrome/PageChromeContext";
import { saveServerCsv } from "@/libs/utils/csvUtils/csv";
import { withQuery } from "@/services/http";
import { useAppDispatch, useAppSelector } from "@/store/hooks";
import { useAuthState } from "@/store/slices/auth";
import { loadInvoiceSettings, selectInvoiceSettings } from "@/store/slices/invoiceSettings";
import { InvoiceDialog } from "./components/InvoiceDialog";
import { ReturnDialog } from "./components/ReturnDialog";
import { ReturnSummary } from "./components/ReturnSummary";
import {
  channelLabel,
  channelTone,
  inr2,
  payLabel,
  saleDate,
  canReturnSale,
  tenderTone,
  SALE_PERIODS,
  SALE_TENDERS,
  type SalePeriod,
} from "@/libs/utils/salesUtils/model";
import {
  createSaleReturnRequest,
  loadSales,
  readSaleDetail,
  selectSaleDetail,
  selectSaleRows,
  selectSaleSave,
  selectSales,
} from "@/store/slices/sales";

function shownPhone(phone: string, name: string) {
  const ten = phone.replace(/\D/g, "").slice(-10);
  if (!ten || /walk[\s-]?in/i.test(name) || ten === "9999999999") return null;
  return phone;
}

export function SalesPage({ lockedChannel }: { lockedChannel?: "hospital" } = {}) {
  const { session } = useAuthState();
  const canReturn = canReturnSale(session?.account.pharmacyRole, session?.account.permissions);
  const params = useParams();
  const register = useRegisterQuery();
  const navigate = useNavigate();
  const dispatch = useAppDispatch();
  const needle = useDebounced(register.q.trim());
  const channel = lockedChannel ?? register.get("channel");
  const tender = register.get("tender");
  const paid = register.get("paid");
  const home = lockedChannel ? "/hospital-sales" : "/sales";
  const list = asyncView(useAppSelector(selectSales));
  const detail = asyncView(useAppSelector(selectSaleDetail));
  const returnState = asyncView(useAppSelector(selectSaleSave));
  const settings = asyncView(useAppSelector(selectInvoiceSettings));
  const today = kolkataDay();
  const thisMonth = expenseRange("this-month", today);
  const saleChoices = SALE_PERIODS.map((item) =>
    item.key === "custom" ? item : { ...item, ...expenseRange(item.key, today) },
  );
  useEffect(() => {
    if (register.from || register.to) return;
    const range = expenseRange("this-month", kolkataDay());
    register.setQuery({ from: range.from, to: range.to });
  }, [register, register.from, register.to]);
  useEffect(() => {
    if (!register.from && !register.to) return;
    void dispatch(
      loadSales({
        page: register.page,
        size: 25,
        q: needle || undefined,
        from: register.from,
        to: register.to,
        channel: channel || undefined,
        tender: tender || undefined,
        paid: paid || undefined,
      }),
    );
  }, [channel, dispatch, needle, paid, register.from, register.page, register.to, tender]);
  const held = useRef(list.data);
  if (list.data) held.current = list.data;
  const shown = list.data ?? held.current;
  const saleRows = useAppSelector(selectSaleRows);
  const [opened, setOpened] = useState<string | null>(null);
  const [returning, setReturning] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const selectedId = params.id ?? opened;
  useEffect(() => {
    if (!selectedId) return;
    void dispatch(readSaleDetail(selectedId));
    void dispatch(loadInvoiceSettings());
  }, [dispatch, selectedId]);
  const listed = saleRows ?? [];
  const loaded = detail.data?.bill;
  const sale = selectedId && loaded?.number === selectedId ? loaded : null;
  const saleReturn =
    selectedId && detail.data?.saleReturn?.number === selectedId ? detail.data.saleReturn : null;
  usePageChrome(
    saleReturn ? `Return ${saleReturn.number}` : sale ? `Invoice ${sale.number}` : undefined,
    saleReturn || sale ? "Sale detail" : undefined,
  );
  usePageExport(
    selectedId
      ? null
      : {
          run: () =>
            saveServerCsv(
              lockedChannel ? "hospital-sales.csv" : "sales.csv",
              withQuery("/pharmacy/bills/export", {
                q: needle || undefined,
                from: register.from,
                to: register.to,
                channel: channel || undefined,
                tender: tender || undefined,
                paid: paid || undefined,
              }),
            ),
        },
  );

  function close() {
    setReturning(false);
    setError(null);
    setOpened(null);
    if (params.id) navigate(home);
  }

  if (list.isLoading && !shown) {
    return <Text className="text-sm text-muted">Loading sales</Text>;
  }

  const period =
    register.get("period") === "custom"
      ? "custom"
      : matchDateRange(register.from, register.to, saleChoices);
  const filtered =
    needle.length > 0 ||
    (!lockedChannel && channel.length > 0) ||
    tender.length > 0 ||
    paid.length > 0 ||
    register.from !== thisMonth.from ||
    register.to !== thisMonth.to;
  const month = shown;

  return (
    <Box className="mx-auto max-w-[1680px]">
      {list.isError ? (
        <Text className="mb-3 text-13 font-bold text-rose" role="alert">
          {problemMessage(list.error, "Could not load sales")}
        </Text>
      ) : null}
      {!lockedChannel &&
      month?.salesThisMonth != null &&
      month.returnsThisMonth != null &&
      month.netThisMonth != null ? (
        <StatStrip
          items={[
            { label: "This calendar month sales", value: inr2(month.salesThisMonth) },
            { label: "This calendar month returns", value: inr2(month.returnsThisMonth) },
            { label: "This calendar month net", value: inr2(month.netThisMonth) },
          ]}
        />
      ) : null}
      <FilterBar label="Sales filters">
        <SearchField
          label="Search sales"
          placeholder="Invoice, phone, customer…"
          value={register.q}
          onChange={(value) => register.setQuery({ q: value })}
        />
        <DateRangePicker
          label="Sale period"
          value={period}
          from={register.from}
          to={register.to}
          choices={saleChoices}
          onChoice={(next) => {
            if (next === "custom") {
              register.setQuery({ period: "custom" });
              return;
            }
            const range = expenseRange(next as SalePeriod, today);
            register.setQuery({ period: null, from: range.from, to: range.to });
          }}
          onFrom={(value) => register.setQuery({ period: "custom", from: value })}
          onTo={(value) => register.setQuery({ period: "custom", to: value })}
        />
        {lockedChannel ? null : (
          <FilterSelect
            aria-label="Sale channel"
            value={
              channel === "online" || channel === "counter" || channel === "hospital" ? channel : ""
            }
            onChange={(event) => register.setQuery({ channel: event.target.value || null })}
          >
            <option value="">All channels</option>
            <option value="counter">Counter</option>
            <option value="online">Online</option>
            <option value="hospital">Hospital</option>
          </FilterSelect>
        )}
        <FilterSelect
          aria-label="Payment Type"
          value={payLabel(tender) === "—" ? "" : tender}
          onChange={(event) => register.setQuery({ tender: event.target.value || null })}
        >
          <option value="">All tenders</option>
          {SALE_TENDERS.map((item) => (
            <option key={item} value={item}>
              {payLabel(item)}
            </option>
          ))}
        </FilterSelect>
        <FilterSelect
          aria-label="Payment status"
          value={paid}
          onChange={(event) => register.setQuery({ paid: event.target.value || null })}
        >
          <option value="">All payments</option>
          <option value="paid">Paid</option>
          <option value="unpaid">Unpaid</option>
          <option value="partial">Partially Paid</option>
        </FilterSelect>
      </FilterBar>
      <DataTable
        rows={listed}
        rowKey={(row) => row.number}
        empty={filtered ? "No sales match your search." : "No sales yet."}
        onRowActivate={(row) => setOpened(row.number)}
        columns={[
          ...(lockedChannel
            ? []
            : [
                {
                  key: "channel",
                  header: "Channel",
                  render: (row: (typeof listed)[number]) => (
                    <TonePill tone={channelTone(row.channel)}>{channelLabel(row.channel)}</TonePill>
                  ),
                },
              ]),
          {
            key: "number",
            header: "Invoice no.",
            render: (row) => (
              <Stack direction="row" align="center" className="gap-1.5">
                <Button type="button" variant="link" onClick={() => setOpened(row.number)}>
                  {row.number}
                </Button>
                {row.type === "return" || row.number.startsWith("RET") ? (
                  <TonePill tone="rose">Return</TonePill>
                ) : null}
              </Stack>
            ),
          },
          {
            key: "patient",
            header: lockedChannel ? "Hospital" : "Customer",
            render: (row) => {
              const phone = shownPhone(row.patientPhone, row.patientName);
              return (
                <NameCell
                  title={row.patientName}
                  subtitle={
                    phone ? (
                      <Link
                        to={`${lockedChannel ? "/hospitals" : "/patients"}?q=${encodeURIComponent(phone)}`}
                        className="font-semibold text-ink-2 hover:text-ink hover:underline"
                      >
                        {displayPhone(phone)}
                      </Link>
                    ) : undefined
                  }
                />
              );
            },
          },
          {
            key: "tender",
            header: "Tender",
            render: (row) => (
              <NameCell
                title={<TonePill tone={tenderTone(row.tender)}>{payLabel(row.tender)}</TonePill>}
                subtitle={row.tenderReference || undefined}
              />
            ),
          },
          {
            key: "date",
            header: "Date",
            render: (row) => saleDate(row.soldAt),
          },
          {
            key: "items",
            header: "Items",
            align: "right",
            cellClassName: "tabular-nums",
            render: (row) => row.items ?? "—",
          },
          {
            key: "amount",
            header: "Amount",
            align: "right",
            cellClassName: "font-bold whitespace-nowrap tabular-nums",
            render: (row) => inr2(row.payable),
          },
        ]}
      />
      <PageBar
        page={shown?.page ?? register.page}
        size={shown?.size ?? 25}
        total={shown?.total ?? listed.length}
        onPage={(next) => register.setQuery({ page: next })}
      />
      {saleReturn ? <ReturnSummary saleReturn={saleReturn} onClose={close} /> : null}
      {sale && !returning ? (
        <InvoiceDialog
          sale={sale}
          settings={settings.data}
          canReturn={canReturn}
          onClose={close}
          onReturn={() => {
            setError(null);
            setReturning(true);
          }}
        />
      ) : null}
      {sale && returning ? (
        <ReturnDialog
          sale={sale}
          saving={returnState.isLoading}
          error={error}
          onClose={() => {
            setError(null);
            setReturning(false);
          }}
          onReturn={async (lines, key) => {
            setError(null);
            const result = await dispatch(
              createSaleReturnRequest({ id: sale.number, body: { lines }, key }),
            );
            const fault = actionError(result, "Could not save this return");
            if (fault) setError(fault);
            else close();
          }}
        />
      ) : null}
    </Box>
  );
}
