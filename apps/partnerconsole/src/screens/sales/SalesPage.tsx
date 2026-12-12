import { useEffect, useRef, useState, type ChangeEvent } from "react";
import { Link, useNavigate, useParams } from "react-router-dom";
import {
  Box,
  Button,
  CardLine,
  DateFields,
  FilterField,
  FitText,
  Input,
  Select,
  Stack,
  Text,
} from "@medmate/ui";

import { PageBar } from "@/components/molecules/PageBar";
import { useDebounced } from "@/libs/hooks/useDebounced";
import { displayPhone } from "@/libs/utils/phoneUtils";
import { useRegisterQuery } from "@/libs/hooks/useRegisterQuery";
import { asyncView } from "@/libs/types/asyncState";
import { actionError, problemMessage } from "@/libs/utils/problemMessage";
import { usePageChrome } from "@/components/organisms/PageChrome/PageChromeContext";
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
  typeLabel,
  canReturnSale,
  type SaleRow,
  type SaleStats,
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

export function SalesPage() {
  const { session } = useAuthState();
  const canReturn = canReturnSale(session?.account.pharmacyRole, session?.account.permissions);
  const params = useParams();
  const register = useRegisterQuery();
  const navigate = useNavigate();
  const dispatch = useAppDispatch();
  const needle = useDebounced(register.q.trim());
  const kind = register.get("type");
  const channel = register.get("channel");
  const list = asyncView(useAppSelector(selectSales));
  const detail = asyncView(useAppSelector(selectSaleDetail));
  const returnState = asyncView(useAppSelector(selectSaleSave));
  const settings = asyncView(useAppSelector(selectInvoiceSettings));
  useEffect(() => {
    void dispatch(
      loadSales({
        page: register.page,
        size: 25,
        q: needle || undefined,
        from: register.from || undefined,
        to: register.to || undefined,
        type: kind === "sale" || kind === "return" ? kind : undefined,
        channel: channel === "counter" || channel === "online" ? channel : undefined,
      }),
    );
  }, [dispatch, register.page, needle, register.from, register.to, kind, channel]);
  const salesCache = useRef<SaleRow[]>([]);
  const statsCache = useRef<SaleStats | undefined>(undefined);
  const saleRows = useAppSelector(selectSaleRows);
  if (saleRows) salesCache.current = saleRows;
  if (list.data?.stats) statsCache.current = list.data.stats;
  const [opened, setOpened] = useState<string | null>(null);
  const [returning, setReturning] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const selectedId = params.id ?? opened;
  useEffect(() => {
    if (!selectedId) return;
    void dispatch(readSaleDetail(selectedId));
    void dispatch(loadInvoiceSettings());
  }, [dispatch, selectedId]);
  const listed = saleRows ?? salesCache.current;
  const rows = listed;
  const stats = list.data?.stats ?? statsCache.current;
  const loaded = detail.data?.sale;
  const sale = selectedId && loaded?.id === selectedId ? loaded : null;
  const chromeTitle =
    sale?.type === "sale"
      ? `Invoice ${sale.invoiceNumber}`
      : sale?.type === "return"
        ? `Return ${sale.id}`
        : undefined;
  usePageChrome(chromeTitle, chromeTitle ? "Sale detail" : undefined);

  function close() {
    setReturning(false);
    setError(null);
    setOpened(null);
    if (params.id) navigate("/sales");
  }

  if (list.isLoading && !list.data && salesCache.current.length === 0) {
    return <Text className="text-[13.5px] text-muted">Loading sales</Text>;
  }

  return (
    <Box className="mx-auto max-w-[1680px]">
      {list.isError ? (
        <Text className="mb-3 text-[12.5px] font-bold text-rose" role="alert">
          {problemMessage(list.error, "Could not load sales")}
        </Text>
      ) : null}
      <Stack direction="row" align="end" wrap className="mb-4 gap-3">
        <DateFields
          from={register.from}
          to={register.to}
          onFrom={(value) => register.setQuery({ from: value })}
          onTo={(value) => register.setQuery({ to: value })}
        />
        <FilterField label="Type">
          <Select
            aria-label="Sale type"
            value={kind === "return" ? "return" : kind === "sale" ? "sale" : ""}
            onChange={(event) => register.setQuery({ type: event.target.value || null })}
            className="min-w-[140px]"
          >
            <option value="">All</option>
            <option value="sale">Sales</option>
            <option value="return">Returns</option>
          </Select>
        </FilterField>
        <FilterField label="Channel">
          <Select
            aria-label="Sale channel"
            value={channel === "online" ? "online" : channel === "counter" ? "counter" : ""}
            onChange={(event) => register.setQuery({ channel: event.target.value || null })}
            className="min-w-[140px]"
          >
            <option value="">All</option>
            <option value="counter">Counter</option>
            <option value="online">Online</option>
          </Select>
        </FilterField>
        <FilterField label="Search" className="w-[260px]">
          <Input
            aria-label="Search sales"
            placeholder="Invoice, phone, product, batch…"
            value={register.q}
            onChange={(event: ChangeEvent<HTMLInputElement>) =>
              register.setQuery({ q: event.target.value })
            }
          />
        </FilterField>
      </Stack>
      {stats ? (
        <Box className="mb-4 grid min-w-0 grid-cols-[repeat(auto-fit,minmax(min(100%,168px),1fr))] gap-3">
          <Stat
            label="Sales this month"
            value={inr2(stats.salesThisMonth)}
            hint={`${stats.saleCount} invoices`}
          />
          <Stat
            label="Returns this month"
            value={inr2(stats.returnsThisMonth)}
            hint={`${stats.returnCount} returns`}
          />
          <Stat
            label="Net this month"
            value={inr2(stats.netThisMonth)}
            hint="Sales minus returns"
          />
        </Box>
      ) : null}
      <Box className="overflow-hidden rounded-md border border-line bg-paper">
        <Box className="overflow-x-auto">
          <table className="w-full border-separate border-spacing-0 text-[13.5px]">
            <thead>
              <tr>
                {[
                  "Type",
                  "Channel",
                  "Invoice no.",
                  "Patient",
                  "Phone",
                  "Pay",
                  "Date",
                  "Items",
                  "Amount",
                ].map((heading) => (
                  <th
                    key={heading}
                    className={`sticky top-0 z-[1] border-b border-line bg-wash-2 px-3.5 py-[11px] text-xs font-bold tracking-[0.07em] whitespace-nowrap text-muted uppercase ${["Items", "Amount"].includes(heading) ? "text-right" : "text-left"}`}
                  >
                    {heading}
                  </th>
                ))}
              </tr>
            </thead>
            <tbody>
              {rows.length === 0 ? (
                <tr>
                  <td colSpan={9} className="border-t border-line px-3 py-6 text-center text-muted">
                    <Text className="text-[13px] text-muted">
                      {register.q.trim() || register.from || register.to || kind || channel
                        ? "No sales match your search."
                        : "No sales yet."}
                    </Text>
                  </td>
                </tr>
              ) : null}
              {rows.map((row) => (
                <tr key={row.id}>
                  <td className="border-t border-line px-3.5 py-[11px]">
                    <Text
                      as="span"
                      className="inline-flex items-center rounded-full bg-gray-pill px-[9px] py-[3px] text-[11px] font-bold text-muted"
                    >
                      {typeLabel(row.type)}
                    </Text>
                  </td>
                  <td className="border-t border-line px-3.5 py-[11px]">
                    <Text
                      as="span"
                      className={cn(
                        "inline-flex items-center rounded-full px-[9px] py-[3px] text-[11px] font-bold whitespace-nowrap",
                        channelTone(row.channel),
                      )}
                    >
                      {channelLabel(row.channel)}
                    </Text>
                  </td>
                  <td className="border-t border-line px-3.5 py-[11px]">
                    <Button type="button" variant="link" onClick={() => setOpened(row.id)}>
                      {row.type === "return" ? row.id : row.invoiceNumber}
                    </Button>
                    {row.type === "return" ? (
                      <Text as="span" className="mt-0.5 block text-[11px] text-muted">
                        Invoice{" "}
                        <Button
                          type="button"
                          variant="link"
                          className="text-[11px]"
                          onClick={() => setOpened(row.invoiceNumber)}
                        >
                          {row.invoiceNumber}
                        </Button>
                      </Text>
                    ) : null}
                  </td>
                  <td className="border-t border-line px-3.5 py-[11px]">{row.patientName}</td>
                  <td className="border-t border-line px-3.5 py-[11px]">
                    {row.patientPhone ? (
                      <Link
                        to={`/patients?q=${encodeURIComponent(row.patientPhone)}`}
                        className="font-semibold text-ink-2 hover:text-ink hover:underline"
                      >
                        {displayPhone(row.patientPhone)}
                      </Link>
                    ) : (
                      "—"
                    )}
                  </td>
                  <td className="border-t border-line px-3.5 py-[11px]">{payLabel(row.payMode)}</td>
                  <td className="border-t border-line px-3.5 py-[11px]">
                    {saleDate(row.recordedAt)}
                  </td>
                  <td className="border-t border-line px-3.5 py-[11px] text-right tabular-nums">
                    {row.items}
                  </td>
                  <td className="border-t border-line px-3.5 py-[11px] text-right font-bold whitespace-nowrap tabular-nums">
                    {inr2(row.amount)}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </Box>
        <PageBar
          page={list.data?.page ?? register.page}
          size={list.data?.size ?? 25}
          total={list.data?.total ?? listed.length}
          onPage={(next) => register.setQuery({ page: next })}
        />
      </Box>
      {sale?.type === "sale" && !returning ? (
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
      {sale?.type === "sale" && returning ? (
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
              createSaleReturnRequest({ id: sale.invoiceNumber, body: { lines } }),
            );
            const fault = actionError(result, "Could not save this return");
            if (fault) setError(fault);
            else close();
          }}
        />
      ) : null}
      {sale?.type === "return" ? <ReturnSummary sale={sale} onClose={close} /> : null}
    </Box>
  );
}

function Stat({ label, value, hint }: { label: string; value: string; hint: string }) {
  return (
    <Box className="min-w-0 max-w-full overflow-hidden rounded-md border border-line bg-paper p-4">
      <CardLine className="text-[11px] font-bold text-muted uppercase">{label}</CardLine>
      <FitText className="text-[22px] font-bold text-dark">{value}</FitText>
      <CardLine className="text-[12px] text-muted">{hint}</CardLine>
    </Box>
  );
}
