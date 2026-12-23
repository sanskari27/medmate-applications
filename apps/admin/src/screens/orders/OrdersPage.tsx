import { useMemo, useState, useEffect } from "react";
import { useAppDispatch, useAppSelector } from "@/store";
import { awaitingData } from "@/libs/types/asyncState";
import { fetchOrders, selectOrders } from "@/store/slices/orders";
import { Link, useNavigate } from "react-router-dom";
import { Box, Button, DataTable, Field, Input, Text } from "@medmate/ui";
import { IconReceipt } from "@/components/atoms/Icon";
import { PageBar } from "@/components/molecules/PageBar";
import { cn } from "@/libs/utils/className";
import { StatusPill } from "@/components/molecules/StatusPill/StatusPill";
import {
  DELIVERY_TYPES,
  ORDER_SORTS,
  ORDER_STATUSES,
  PAYMENT_METHODS,
  PAYMENT_STATUSES,
  PRESCRIPTION_FILTERS,
  deliveryLabel,
  formatWhen,
  localInputToIso,
  money,
  paymentLabel,
  prescriptionFilterLabel,
  shortId,
  sortLabel,
  statusLabel,
} from "@/libs/utils/orders/model";
import { problemMessage } from "@/libs/utils/problemMessage";
import type {
  DeliveryType,
  OrderSort,
  OrderStatus,
  OrderStatusFilter,
  OrderSummary,
  PaymentMethod,
  PaymentStatus,
  PrescriptionFilter,
} from "@/libs/types/orders";

const PAGE_SIZE = 25;

const STATUS_SHORT: Record<OrderStatus, string> = {
  PAYMENT_PENDING: "Payment",
  PRESCRIPTION_PENDING: "Prescription",
  CONFIRMATION_PENDING: "Confirm",
  ASSIGNING_RIDER: "Assigning",
  RIDER_ASSIGNED: "Assigned",
  RIDER_ARRIVED_PHARMACY: "At pharmacy",
  RIDER_ON_THE_WAY: "En route",
  RIDER_ARRIVED_CUSTOMER: "At customer",
  DELIVERED: "Delivered",
  CANCELLED: "Cancelled",
};

const selectClass =
  "w-full cursor-pointer rounded-sm border border-line-2 bg-paper px-3 py-[9px] text-[13.5px] text-ink outline-none hover:border-[#b9d0c2] focus:border-mid focus:shadow-focus";

function customerLabel(row: OrderSummary) {
  return row.customerPhone ?? "Unknown customer";
}

function placeLabel(row: OrderSummary) {
  return [row.city, row.pincode].filter(Boolean).join(" · ");
}

function orderPharmacy(row: OrderSummary) {
  return row.pharmacyNames.length > 0 ? row.pharmacyNames.join(", ") : "—";
}

export function OrdersPage() {
  const navigate = useNavigate();
  const [page, setPage] = useState(1);
  const [q, setQ] = useState("");
  const [search, setSearch] = useState("");
  const [status, setStatus] = useState<OrderStatusFilter>("");
  const [paymentStatus, setPaymentStatus] = useState<PaymentStatus | "">("");
  const [paymentMethod, setPaymentMethod] = useState<PaymentMethod | "">("");
  const [deliveryType, setDeliveryType] = useState<DeliveryType | "">("");
  const [prescription, setPrescription] = useState<PrescriptionFilter>("any");
  const [fromLocal, setFromLocal] = useState("");
  const [toLocal, setToLocal] = useState("");
  const [sort, setSort] = useState<OrderSort>("newest");
  const [filtersOpen, setFiltersOpen] = useState(false);

  const query = useMemo(
    () => ({
      page,
      size: PAGE_SIZE,
      q: search || undefined,
      status,
      paymentStatus,
      paymentMethod,
      deliveryType,
      prescription,
      from: localInputToIso(fromLocal),
      to: localInputToIso(toLocal),
      sort,
    }),
    [
      page,
      search,
      status,
      paymentStatus,
      paymentMethod,
      deliveryType,
      prescription,
      fromLocal,
      toLocal,
      sort,
    ],
  );

  const dispatch = useAppDispatch();
  const list = useAppSelector(selectOrders);
  useEffect(() => {
    void dispatch(fetchOrders(query));
  }, [dispatch, query]);
  const orders = list.data?.orders ?? [];
  const counts = list.data?.counts ?? {};
  const total = list.data?.total ?? 0;
  const refinedCount = [
    paymentMethod,
    paymentStatus,
    deliveryType,
    prescription !== "any" ? prescription : "",
    fromLocal,
    toLocal,
  ].filter(Boolean).length;
  const canClear = refinedCount > 0 || status !== "" || search !== "" || sort !== "newest";

  function resetPage() {
    setPage(1);
  }

  function pickStatus(next: OrderStatusFilter) {
    setStatus(next);
    // The order that waited longest needs help first.
    if (next === "STUCK") setSort("oldest");
    else if (status === "STUCK") setSort("newest");
    resetPage();
  }

  function applySearch() {
    setSearch(q.trim());
    resetPage();
  }

  function clearFilters() {
    setQ("");
    setSearch("");
    setStatus("");
    setPaymentStatus("");
    setPaymentMethod("");
    setDeliveryType("");
    setPrescription("any");
    setFromLocal("");
    setToLocal("");
    setSort("newest");
    setFiltersOpen(false);
    resetPage();
  }

  return (
    <Box className="overflow-hidden rounded-xl border border-line bg-paper shadow-sm">
      <div className="flex flex-col gap-3 p-3 sm:flex-row sm:items-center sm:p-4">
        <div className="flex min-w-0 flex-1">
          <Input
            aria-label="Search orders"
            value={q}
            onChange={(event) => setQ(event.target.value)}
            onKeyDown={(event) => {
              if (event.key === "Enter") applySearch();
            }}
            placeholder="Order id, phone, name, coupon, pharmacy"
            className="rounded-r-none border-r-0"
          />
          <Button type="button" className="rounded-l-none" onClick={applySearch}>
            Search
          </Button>
        </div>
        <label className="sr-only" htmlFor="order-sort">
          Sort orders
        </label>
        <select
          id="order-sort"
          aria-label="Sort orders"
          data-slot="select"
          className={cn(selectClass, "sm:w-44")}
          value={sort}
          onChange={(event) => {
            setSort(event.target.value as OrderSort);
            resetPage();
          }}
        >
          {ORDER_SORTS.map((value) => (
            <option key={value} value={value}>
              {sortLabel(value)}
            </option>
          ))}
        </select>
        <Button
          type="button"
          variant={filtersOpen ? "secondary" : "line"}
          aria-expanded={filtersOpen}
          onClick={() => setFiltersOpen((open) => !open)}
        >
          Filters
          {refinedCount > 0 ? (
            <span
              aria-hidden
              className="grid size-5 place-items-center rounded-full bg-mid text-[11px] text-white"
            >
              {refinedCount}
            </span>
          ) : null}
        </Button>
      </div>

      {filtersOpen ? (
        <div className="grid gap-3 border-t border-line px-4 py-4 sm:grid-cols-2 lg:grid-cols-3">
          <Field label="Payment" htmlFor="order-payment">
            <select
              id="order-payment"
              data-slot="select"
              className={selectClass}
              value={paymentMethod}
              onChange={(event) => {
                setPaymentMethod(event.target.value as PaymentMethod | "");
                resetPage();
              }}
            >
              <option value="">Any method</option>
              {PAYMENT_METHODS.map((value) => (
                <option key={value} value={value}>
                  {paymentLabel(value)}
                </option>
              ))}
            </select>
          </Field>
          <Field label="Payment status" htmlFor="order-payment-status">
            <select
              id="order-payment-status"
              data-slot="select"
              className={selectClass}
              value={paymentStatus}
              onChange={(event) => {
                setPaymentStatus(event.target.value as PaymentStatus | "");
                resetPage();
              }}
            >
              <option value="">Any status</option>
              {PAYMENT_STATUSES.map((value) => (
                <option key={value} value={value}>
                  {statusLabel(value)}
                </option>
              ))}
            </select>
          </Field>
          <Field label="Delivery" htmlFor="order-delivery">
            <select
              id="order-delivery"
              data-slot="select"
              className={selectClass}
              value={deliveryType}
              onChange={(event) => {
                setDeliveryType(event.target.value as DeliveryType | "");
                resetPage();
              }}
            >
              <option value="">Any delivery</option>
              {DELIVERY_TYPES.map((value) => (
                <option key={value} value={value}>
                  {deliveryLabel(value)}
                </option>
              ))}
            </select>
          </Field>
          <Field label="Prescription" htmlFor="order-rx">
            <select
              id="order-rx"
              data-slot="select"
              className={selectClass}
              value={prescription}
              onChange={(event) => {
                setPrescription(event.target.value as PrescriptionFilter);
                resetPage();
              }}
            >
              {PRESCRIPTION_FILTERS.map((value) => (
                <option key={value} value={value}>
                  {prescriptionFilterLabel(value)}
                </option>
              ))}
            </select>
          </Field>
          <Field label="From" htmlFor="order-from">
            <Input
              id="order-from"
              type="datetime-local"
              aria-label="From date"
              value={fromLocal}
              onChange={(event) => {
                setFromLocal(event.target.value);
                resetPage();
              }}
            />
          </Field>
          <Field label="To" htmlFor="order-to">
            <Input
              id="order-to"
              type="datetime-local"
              aria-label="To date"
              value={toLocal}
              onChange={(event) => {
                setToLocal(event.target.value);
                resetPage();
              }}
            />
          </Field>
        </div>
      ) : null}

      <div
        className="flex items-center gap-1 overflow-x-auto border-t border-line px-2"
        role="group"
        aria-label="Order status"
      >
        <StatusTab label="All" pressed={status === ""} onClick={() => pickStatus("")} />
        <StatusTab
          label="Stuck"
          pressed={status === "STUCK"}
          onClick={() => pickStatus(status === "STUCK" ? "" : "STUCK")}
        />
        {ORDER_STATUSES.map((value) => (
          <StatusTab
            key={value}
            label={STATUS_SHORT[value]}
            count={counts[value] ?? 0}
            title={statusLabel(value)}
            pressed={status === value}
            onClick={() => pickStatus(status === value ? "" : value)}
          />
        ))}
        <Text
          as="span"
          variant="muted"
          className="ml-auto hidden shrink-0 pr-2 tabular-nums sm:inline"
        >
          {total} {total === 1 ? "order" : "orders"}
        </Text>
      </div>

      {canClear ? (
        <div className="flex justify-end border-t border-line px-4 py-2">
          <Button type="button" variant="ghost" size="sm" onClick={clearFilters}>
            Clear filters
          </Button>
        </div>
      ) : null}

      {list.status === "failed" ? (
        <Text
          className="border-t border-line px-4 py-3 text-[12.5px] font-bold text-rose"
          role="alert"
        >
          {problemMessage(list.error, "Could not load orders")}
        </Text>
      ) : null}

      {awaitingData(list) && !list.data ? (
        <Text className="border-t border-line px-4 py-8 text-[13.5px] text-muted">
          Loading orders
        </Text>
      ) : orders.length === 0 && list.status !== "failed" ? (
        <Box className="border-t border-line px-6 py-14 text-center">
          <Box className="mx-auto mb-3 grid h-11 w-11 place-items-center rounded-xl bg-wash text-mid">
            <IconReceipt size={22} />
          </Box>
          <Text className="text-[15px] font-bold text-dark">No orders match these filters.</Text>
          <Text className="mt-1.5 text-[13px] text-muted">
            Widen the search or clear status and date filters.
          </Text>
        </Box>
      ) : (
        <DataTable
          className="rounded-none border-x-0 border-b-0 shadow-none"
          tableClassName="table-fixed"
          rows={orders}
          rowKey={(row) => row.id}
          onRowActivate={(row) => navigate(`/orders/${row.id}`)}
          columns={[
            {
              key: "customer",
              header: "Customer",
              cellClassName: "overflow-hidden align-top",
              render: (row) => {
                const place = placeLabel(row);
                return (
                  <>
                    <Text className="truncate text-[15px] font-bold text-dark">
                      {row.customerName?.trim() || customerLabel(row)}
                    </Text>
                    <Text className="mt-0.5 truncate text-[12.5px] text-muted">
                      {row.customerName ? <span>{customerLabel(row)}</span> : null}
                      {row.customerName && place ? " · " : null}
                      {place ? <span>{place}</span> : null}
                      {!row.customerName && !place ? "—" : null}
                    </Text>
                  </>
                );
              },
            },
            {
              key: "order",
              header: "Order",
              cellClassName: "overflow-hidden align-top",
              render: (row) => (
                <>
                  <Text className="truncate text-[13.5px] font-bold text-ink">
                    {orderPharmacy(row)}
                  </Text>
                  <Text className="mt-0.5 truncate text-[12.5px] text-muted">
                    <Link
                      to={`/orders/${row.id}`}
                      title={row.id}
                      className="font-mono font-bold text-mid underline-offset-2 hover:underline"
                    >
                      {shortId(row.id)}
                    </Link>
                    {" · "}
                    <time dateTime={row.createdAt}>{formatWhen(row.createdAt)}</time>
                  </Text>
                  <Text className="mt-0.5 truncate text-[12.5px] text-muted">
                    {deliveryLabel(row.deliveryType)} · {row.lineCount}{" "}
                    {row.lineCount === 1 ? "item" : "items"}
                    {row.requiresPrescription ? " · Rx" : ""}
                    {row.riderAssigned ? " · Rider" : ""}
                  </Text>
                </>
              ),
            },
            {
              key: "payment",
              header: "Payment",
              cellClassName: "overflow-hidden align-top",
              render: (row) => (
                <>
                  <Text className="truncate font-bold text-ink">
                    {paymentLabel(row.paymentMethod)}
                  </Text>
                  <Text className="mt-0.5 truncate text-[12.5px] text-muted">
                    {statusLabel(row.paymentStatus)}
                    {row.couponCode ? ` · ${row.couponCode}` : ""}
                  </Text>
                </>
              ),
            },
            {
              key: "payable",
              header: "Payable",
              align: "right",
              cellClassName: "overflow-hidden align-top",
              render: (row) => (
                <Text className="font-bold whitespace-nowrap tabular-nums text-ink">
                  {money(row.payable)}
                </Text>
              ),
            },
            {
              key: "status",
              header: "Status",
              cellClassName: "overflow-hidden align-top",
              render: (row) => <StatusPill status={row.status} />,
            },
          ]}
        />
      )}

      {total > 0 ? <PageBar page={page} size={PAGE_SIZE} total={total} onPage={setPage} /> : null}
    </Box>
  );
}

function StatusTab({
  label,
  count,
  title,
  pressed,
  onClick,
}: {
  label: string;
  count?: number;
  title?: string;
  pressed: boolean;
  onClick: () => void;
}) {
  return (
    <button
      type="button"
      title={title ?? label}
      aria-label={title ?? label}
      aria-pressed={pressed}
      className={cn(
        "inline-flex shrink-0 cursor-pointer items-center gap-1.5 border-b-2 px-3 py-3 text-[12.5px] font-bold whitespace-nowrap transition-colors duration-200 focus-visible:outline-none focus-visible:shadow-focus",
        pressed ? "border-mid text-dark" : "border-transparent text-muted hover:text-ink",
      )}
      onClick={onClick}
    >
      {label}
      {count != null ? (
        <span className={cn("tabular-nums", pressed ? "text-mid" : "text-faint")}>{count}</span>
      ) : null}
    </button>
  );
}
