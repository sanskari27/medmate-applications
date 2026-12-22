import { useEffect, useRef, useState, type ChangeEvent } from "react";
import { Link, useNavigate, useParams } from "react-router-dom";
import { Box, Button, DataTable, FilterField, Input, Select, Stack, Text } from "@medmate/ui";
import { DateRangePicker } from "@/components/molecules/DateRangePicker";
import { FilterBar, FilterChoice, FilterRange } from "@/components/organisms/FilterBar";
import { useDateFilter } from "@/libs/hooks/useDateFilter";
import { csvValues, moneyParam, toggleCsv } from "@/libs/utils/filterQuery/filterQuery";

import { PageBar } from "@/components/molecules/PageBar";
import { useDebounced } from "@/libs/hooks/useDebounced";
import { kolkataDay } from "@/libs/utils/dateUtils";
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
  canReturnSale,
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
  const type = register.get("type");
  const minPayable = register.get("minPayable");
  const maxPayable = register.get("maxPayable");
  const discount = register.get("discount");
  const rx = register.get("rx");
  const productId = register.get("productId");
  const home = lockedChannel ? "/hospital-sales" : "/sales";
  const list = asyncView(useAppSelector(selectSales));
  const detail = asyncView(useAppSelector(selectSaleDetail));
  const returnState = asyncView(useAppSelector(selectSaleSave));
  const settings = asyncView(useAppSelector(selectInvoiceSettings));
  const today = kolkataDay();
  const dates = useDateFilter(today);
  useEffect(() => {
    void dispatch(
      loadSales({
        page: register.page,
        size: 25,
        q: needle || undefined,
        from: dates.from,
        to: dates.to,
        channel: channel || undefined,
        tender: tender || undefined,
        paid: paid || undefined,
        type: type || undefined,
        minPayable: moneyParam(minPayable) ?? undefined,
        maxPayable: moneyParam(maxPayable) ?? undefined,
        discount: discount || undefined,
        rx: rx || undefined,
        productId: productId || undefined,
      }),
    );
  }, [
    channel,
    dates.from,
    dates.to,
    discount,
    dispatch,
    maxPayable,
    minPayable,
    needle,
    paid,
    productId,
    register.page,
    rx,
    tender,
    type,
  ]);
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

  function close() {
    setReturning(false);
    setError(null);
    setOpened(null);
    if (params.id) navigate(home);
  }

  if (list.isLoading && !shown) {
    return <Text className="text-sm text-muted">Loading sales</Text>;
  }

  const extraCount = [
    lockedChannel ? "" : channel,
    tender,
    paid,
    type,
    minPayable,
    maxPayable,
    discount,
    rx,
    productId,
  ].filter(Boolean).length;
  const filtered = needle.length > 0 || extraCount > 0 || dates.preset !== "this-month";
  const month = shown;

  return (
    <Box className="mx-auto max-w-[1680px]">
      {list.isError ? (
        <Text className="mb-3 text-13 font-bold text-rose" role="alert">
          {problemMessage(list.error, "Could not load sales")}
        </Text>
      ) : null}
      <FilterBar
        primary={
          <>
            <DateRangePicker
              preset={dates.preset}
              from={dates.from}
              to={dates.to}
              today={today}
              onChange={(next) => dates.choose(next.preset, next.from, next.to)}
            />
            {lockedChannel ? null : (
              <FilterField label="Channel">
                <Select
                  aria-label="Sale channel"
                  value={csvValues(channel)[0] ?? ""}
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
          </>
        }
        search={
          <FilterField label="Search" className="w-[260px]">
            <Input
              aria-label="Search sales"
              placeholder={
                lockedChannel ? "Invoice, phone, hospital…" : "Invoice, phone, customer…"
              }
              value={register.q}
              onChange={(event: ChangeEvent<HTMLInputElement>) =>
                register.setQuery({ q: event.target.value })
              }
            />
          </FilterField>
        }
        extraCount={extraCount}
        extra={
          <>
            <FilterChoice
              label="Type"
              selected={csvValues(type)}
              onToggle={(value) => register.setQuery({ type: toggleCsv(type, value) })}
              options={[
                { value: "sale", label: "Sale" },
                { value: "return", label: "Return" },
              ]}
            />
            <FilterField label="Payment Type">
              <Select
                aria-label="Payment Type"
                value={csvValues(tender).length === 1 ? tender : ""}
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
            <FilterRange
              label="Amount"
              min={minPayable}
              max={maxPayable}
              minLabel="Min amount"
              maxLabel="Max amount"
              onMin={(value) => register.setQuery({ minPayable: value || null })}
              onMax={(value) => register.setQuery({ maxPayable: value || null })}
            />
            <FilterField label="Has discount">
              <Select
                aria-label="Has discount"
                value={discount}
                onChange={(event) => register.setQuery({ discount: event.target.value || null })}
              >
                <option value="">Any</option>
                <option value="yes">Yes</option>
              </Select>
            </FilterField>
            <FilterField label="Has Rx">
              <Select
                aria-label="Has Rx"
                value={rx}
                onChange={(event) => register.setQuery({ rx: event.target.value || null })}
              >
                <option value="">Any</option>
                <option value="yes">Yes</option>
              </Select>
            </FilterField>
            <FilterField label="Product">
              <Input
                aria-label="Product id"
                placeholder="Product id"
                value={productId}
                onChange={(event) => register.setQuery({ productId: event.target.value || null })}
              />
            </FilterField>
          </>
        }
        chips={[
          ...csvValues(channel).map((value) => ({
            key: `channel-${value}`,
            label: channelLabel(value),
            onRemove: () => register.setQuery({ channel: toggleCsv(channel, value) }),
          })),
          ...csvValues(type).map((value) => ({
            key: `type-${value}`,
            label: value === "return" ? "Return" : "Sale",
            onRemove: () => register.setQuery({ type: toggleCsv(type, value) }),
          })),
          ...csvValues(tender).map((value) => ({
            key: `tender-${value}`,
            label: payLabel(value),
            onRemove: () => register.setQuery({ tender: toggleCsv(tender, value) }),
          })),
          ...(paid
            ? [
                {
                  key: "paid",
                  label: paid,
                  onRemove: () => register.setQuery({ paid: null }),
                },
              ]
            : []),
          ...(minPayable || maxPayable
            ? [
                {
                  key: "amount",
                  label: `Amount ${minPayable || "…"}–${maxPayable || "…"}`,
                  onRemove: () => register.setQuery({ minPayable: null, maxPayable: null }),
                },
              ]
            : []),
          ...(discount
            ? [
                {
                  key: "discount",
                  label: "Discount",
                  onRemove: () => register.setQuery({ discount: null }),
                },
              ]
            : []),
          ...(rx
            ? [{ key: "rx", label: "Rx", onRemove: () => register.setQuery({ rx: null }) }]
            : []),
          ...(productId
            ? [
                {
                  key: "product",
                  label: productId,
                  onRemove: () => register.setQuery({ productId: null }),
                },
              ]
            : []),
        ].filter((chip) => !(lockedChannel && chip.key.startsWith("channel-")))}
        onClear={() =>
          register.setQuery({
            channel: lockedChannel ?? null,
            tender: null,
            paid: null,
            type: null,
            minPayable: null,
            maxPayable: null,
            discount: null,
            rx: null,
            productId: null,
          })
        }
      />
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
