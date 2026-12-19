import { useEffect, useRef, useState, type ChangeEvent } from "react";
import { Link, useNavigate, useParams } from "react-router-dom";
import {
  Box,
  Button,
  DataTable,
  DateFields,
  FilterField,
  Input,
  Select,
  Stack,
  Text,
} from "@medmate/ui";

import { PageBar } from "@/components/molecules/PageBar";
import { useDebounced } from "@/libs/hooks/useDebounced";
import { kolkataDay } from "@/libs/utils/dateUtils";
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
  salePeriod,
  salePeriodRange,
  canReturnSale,
  SALE_PERIODS,
  SALE_TENDERS,
} from "@/libs/utils/salesUtils/model";
import { cn } from "@/libs/utils/className";
import {
  createSaleReturnRequest,
  loadSales,
  readSaleDetail,
  selectSaleDetail,
  selectSaleRows,
  selectSaleSave,
  selectSales,
} from "@/store/slices/sales";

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
  useEffect(() => {
    if (register.from || register.to) return;
    const day = kolkataDay();
    register.setQuery({ from: day, to: day });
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
    register.get("period") === "custom" ? "custom" : salePeriod(register.from, register.to, today);
  const filtered =
    needle.length > 0 ||
    (!lockedChannel && channel.length > 0) ||
    tender.length > 0 ||
    paid.length > 0 ||
    register.from !== today ||
    register.to !== today;
  const month = shown;

  return (
    <Box className="mx-auto max-w-[1680px]">
      {list.isError ? (
        <Text className="mb-3 text-13 font-bold text-rose" role="alert">
          {problemMessage(list.error, "Could not load sales")}
        </Text>
      ) : null}
      <Stack direction="row" align="end" wrap className="mb-4 gap-3">
        <FilterField label="Date">
          <Select
            aria-label="Sale period"
            value={period}
            onChange={(event) => {
              const next = event.target.value;
              if (next === "custom") {
                register.setQuery({ period: "custom" });
                return;
              }
              const range = salePeriodRange(Number(next), today);
              register.setQuery({ period: null, from: range.from, to: range.to });
            }}
            className="min-w-[140px]"
          >
            {SALE_PERIODS.map((item) => (
              <option key={item.key} value={item.key}>
                {item.label}
              </option>
            ))}
          </Select>
        </FilterField>
        <DateFields
          from={register.from}
          to={register.to}
          onFrom={(value) => register.setQuery({ period: "custom", from: value })}
          onTo={(value) => register.setQuery({ period: "custom", to: value })}
        />
        {lockedChannel ? null : (
          <FilterField label="Channel">
            <Select
              aria-label="Sale channel"
              value={
                channel === "online" || channel === "counter" || channel === "hospital"
                  ? channel
                  : ""
              }
              onChange={(event) => register.setQuery({ channel: event.target.value || null })}
              className="min-w-[140px]"
            >
              <option value="">All</option>
              <option value="counter">Counter</option>
              <option value="online">Online</option>
              <option value="hospital">Hospital</option>
            </Select>
          </FilterField>
        )}
        <FilterField label="Payment Type">
          <Select
            aria-label="Payment Type"
            value={payLabel(tender) === "—" ? "" : tender}
            onChange={(event) => register.setQuery({ tender: event.target.value || null })}
            className="min-w-[160px]"
          >
            <option value="">All</option>
            {SALE_TENDERS.map((item) => (
              <option key={item} value={item}>
                {payLabel(item)}
              </option>
            ))}
          </Select>
        </FilterField>
        <FilterField label="Payment">
          <Select
            aria-label="Payment status"
            value={paid}
            onChange={(event) => register.setQuery({ paid: event.target.value || null })}
            className="min-w-[160px]"
          >
            <option value="">All</option>
            <option value="paid">Paid</option>
            <option value="unpaid">Unpaid</option>
            <option value="partial">Partially Paid</option>
          </Select>
        </FilterField>
        <FilterField label="Search" className="w-[260px]">
          <Input
            aria-label="Search sales"
            placeholder="Invoice, phone, customer…"
            value={register.q}
            onChange={(event: ChangeEvent<HTMLInputElement>) =>
              register.setQuery({ q: event.target.value })
            }
          />
        </FilterField>
      </Stack>
      {!lockedChannel &&
      month?.salesThisMonth != null &&
      month.returnsThisMonth != null &&
      month.netThisMonth != null ? (
        <Stack direction="row" wrap className="mb-4 gap-6">
          <Text className="text-13 text-muted">
            Sales this month{" "}
            <Text as="span" className="font-bold text-ink tabular-nums">
              {inr2(month.salesThisMonth)}
            </Text>
          </Text>
          <Text className="text-13 text-muted">
            Returns this month{" "}
            <Text as="span" className="font-bold text-ink tabular-nums">
              {inr2(month.returnsThisMonth)}
            </Text>
          </Text>
          <Text className="text-13 text-muted">
            Net this month{" "}
            <Text as="span" className="font-bold text-ink tabular-nums">
              {inr2(month.netThisMonth)}
            </Text>
          </Text>
        </Stack>
      ) : null}
      <DataTable
        rows={listed}
        rowKey={(row) => row.number}
        empty={filtered ? "No sales match your search." : "No sales yet."}
        onRowActivate={(row) => setOpened(row.number)}
        columns={[
          {
            key: "channel",
            header: "Channel",
            render: (row) => (
              <Text
                as="span"
                className={cn(
                  "inline-flex items-center rounded-full px-[9px] py-[3px] text-xs font-bold whitespace-nowrap",
                  channelTone(row.channel),
                )}
              >
                {channelLabel(row.channel)}
              </Text>
            ),
          },
          {
            key: "number",
            header: "Invoice no.",
            render: (row) => (
              <Button type="button" variant="link" onClick={() => setOpened(row.number)}>
                {row.number}
              </Button>
            ),
          },
          {
            key: "patient",
            header: lockedChannel ? "Hospital" : "Customer",
            render: (row) => row.patientName,
          },
          {
            key: "phone",
            header: "Phone",
            render: (row) =>
              row.patientPhone ? (
                <Link
                  to={`${lockedChannel ? "/hospitals" : "/patients"}?q=${encodeURIComponent(row.patientPhone)}`}
                  className="font-semibold text-ink-2 hover:text-ink hover:underline"
                >
                  {displayPhone(row.patientPhone)}
                </Link>
              ) : (
                "—"
              ),
          },
          {
            key: "tender",
            header: "Tender",
            render: (row) =>
              `${payLabel(row.tender)}${row.tenderReference ? ` ${row.tenderReference}` : ""}`,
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
          onReturn={async (lines) => {
            setError(null);
            const result = await dispatch(
              createSaleReturnRequest({ id: sale.number, body: { lines } }),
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
