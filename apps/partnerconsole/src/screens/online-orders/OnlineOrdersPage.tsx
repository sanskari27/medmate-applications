import { useEffect } from "react";
import { Link, useNavigate } from "react-router-dom";
import { Box, Button, DataTable, FilterField, Input, Select, Stack, Text } from "@medmate/ui";
import { DateRangePicker } from "@/components/molecules/DateRangePicker";
import { FilterBar, FilterChoice, FilterRange } from "@/components/organisms/FilterBar";
import { useDateFilter } from "@/libs/hooks/useDateFilter";
import { useDebounced } from "@/libs/hooks/useDebounced";
import { dateRange } from "@/libs/utils/dateRange";
import { kolkataDay } from "@/libs/utils/dateUtils";
import { useRegisterQuery } from "@/libs/hooks/useRegisterQuery";
import { csvValues, moneyParam, toggleCsv } from "@/libs/utils/filterQuery/filterQuery";
import { IconTruck } from "@/components/atoms/Icon";
import { displayPhone } from "@/libs/utils/phoneUtils";
import { cn } from "@/libs/utils/className";
import {
  deliveryLabel,
  formatWhen,
  money,
  paymentLabel,
  shortOrderId,
  statusLabel,
  statusTone,
} from "@/libs/utils/onlineOrdersUtils/model";
import { asyncView } from "@/libs/types/asyncState";
import { problemMessage } from "@/libs/utils/problemMessage";
import { useAppDispatch, useAppSelector } from "@/store/hooks";
import {
  loadOnlineOrders,
  selectOnlineOrderRows,
  selectOnlineOrders,
} from "@/store/slices/onlineOrders";
import type { OnlineOrder } from "@/libs/utils/onlineOrdersUtils/types";

function StatusPill({ status }: { status: string }) {
  return (
    <Text
      as="span"
      className={cn(
        "inline-flex items-center gap-1 rounded-full px-[9px] py-[3px] text-xs font-bold whitespace-nowrap",
        statusTone(status),
      )}
    >
      <Box className="inline-block h-1.5 w-1.5 shrink-0 rounded-full bg-current" />
      {statusLabel(status)}
    </Text>
  );
}

function customerLabel(row: OnlineOrder) {
  return row.address?.receiverPhone ? displayPhone(row.address.receiverPhone) : "Unknown customer";
}

function customerName(row: OnlineOrder) {
  return row.address?.receiverName ?? null;
}

const ORDER_STATUSES = [
  { value: "CONFIRMATION_PENDING", label: "Confirm" },
  { value: "ASSIGNING_RIDER", label: "Assigning" },
  { value: "RIDER_ON_THE_WAY", label: "En route" },
  { value: "DELIVERED", label: "Delivered" },
  { value: "CANCELLED", label: "Cancelled" },
];

export function OnlineOrdersPage() {
  const navigate = useNavigate();
  const dispatch = useAppDispatch();
  const register = useRegisterQuery();
  const needle = useDebounced(register.q.trim());
  const status = register.get("status");
  const paymentMethod = register.get("paymentMethod");
  const paymentStatus = register.get("paymentStatus");
  const deliveryType = register.get("deliveryType");
  const prescription = register.get("prescription");
  const city = register.get("city");
  const minPayable = register.get("minPayable");
  const maxPayable = register.get("maxPayable");
  const today = kolkataDay();
  const dates = useDateFilter(today);
  const list = asyncView(useAppSelector(selectOnlineOrders));
  useEffect(() => {
    const query = {
      q: needle || undefined,
      status: status || undefined,
      paymentMethod: paymentMethod || undefined,
      paymentStatus: paymentStatus || undefined,
      deliveryType: deliveryType || undefined,
      prescription: prescription || undefined,
      from: dates.from,
      to: dates.to,
      city: city || undefined,
      minPayable: moneyParam(minPayable) ?? undefined,
      maxPayable: moneyParam(maxPayable) ?? undefined,
    };
    void dispatch(loadOnlineOrders(query));
    const timer = window.setInterval(() => void dispatch(loadOnlineOrders(query)), 10_000);
    return () => window.clearInterval(timer);
  }, [
    city,
    dates.from,
    dates.to,
    deliveryType,
    dispatch,
    maxPayable,
    minPayable,
    needle,
    paymentMethod,
    paymentStatus,
    prescription,
    status,
  ]);
  const orders = useAppSelector(selectOnlineOrderRows);

  if (list.isLoading && !list.data) {
    return <Text className="text-sm text-muted">Loading online orders</Text>;
  }

  return (
    <Box className="mx-auto max-w-[1680px]">
      {list.isError ? (
        <Text className="mb-3 text-13 font-bold text-rose">
          {problemMessage(list.error, "Could not load online orders")}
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
            <FilterChoice
              label="Status"
              selected={csvValues(status)}
              onToggle={(value) => register.setQuery({ status: toggleCsv(status, value) })}
              options={ORDER_STATUSES}
            />
          </>
        }
        search={
          <FilterField label="Search" className="w-[260px]">
            <Input
              aria-label="Search orders"
              placeholder="Order id, phone, name…"
              value={register.q}
              onChange={(event) => register.setQuery({ q: event.target.value })}
            />
          </FilterField>
        }
        extraCount={
          [
            paymentMethod,
            paymentStatus,
            deliveryType,
            prescription,
            dates.preset !== "this-month" ? dates.preset : "",
            city,
            minPayable,
            maxPayable,
          ].filter(Boolean).length
        }
        extra={
          <>
            <FilterField label="Delivery">
              <Select
                aria-label="Delivery"
                value={deliveryType}
                onChange={(event) =>
                  register.setQuery({ deliveryType: event.target.value || null })
                }
              >
                <option value="">Any delivery</option>
                <option value="INSTANT">Instant</option>
                <option value="STANDARD">Standard</option>
                <option value="HOME_DELIVERY">Home delivery</option>
              </Select>
            </FilterField>
            <FilterField label="Payment method">
              <Select
                aria-label="Payment method"
                value={paymentMethod}
                onChange={(event) =>
                  register.setQuery({ paymentMethod: event.target.value || null })
                }
              >
                <option value="">Any method</option>
                <option value="COD">COD</option>
                <option value="CARD">Card</option>
                <option value="UPI">UPI</option>
                <option value="CASH">Cash</option>
              </Select>
            </FilterField>
            <FilterField label="Payment status">
              <Select
                aria-label="Payment status"
                value={paymentStatus}
                onChange={(event) =>
                  register.setQuery({ paymentStatus: event.target.value || null })
                }
              >
                <option value="">Any status</option>
                <option value="PAID">Paid</option>
                <option value="PENDING">Pending</option>
                <option value="NOT_REQUIRED">Not required</option>
              </Select>
            </FilterField>
            <FilterField label="Prescription">
              <Select
                aria-label="Prescription"
                value={prescription}
                onChange={(event) =>
                  register.setQuery({ prescription: event.target.value || null })
                }
              >
                <option value="">Any</option>
                <option value="required">Required</option>
                <option value="none">None</option>
              </Select>
            </FilterField>
            <FilterField label="City / pincode">
              <Input
                aria-label="City or pincode"
                value={city}
                onChange={(event) => register.setQuery({ city: event.target.value })}
              />
            </FilterField>
            <FilterRange
              label="Payable"
              min={minPayable}
              max={maxPayable}
              minLabel="Min payable"
              maxLabel="Max payable"
              onMin={(value) => register.setQuery({ minPayable: value })}
              onMax={(value) => register.setQuery({ maxPayable: value })}
            />
          </>
        }
        chips={[
          ...csvValues(status).map((value) => ({
            key: `status-${value}`,
            label: ORDER_STATUSES.find((item) => item.value === value)?.label ?? value,
            onRemove: () => register.setQuery({ status: toggleCsv(status, value) }),
          })),
          ...(deliveryType
            ? [
                {
                  key: "delivery",
                  label: deliveryType,
                  onRemove: () => register.setQuery({ deliveryType: null }),
                },
              ]
            : []),
          ...(paymentMethod
            ? [
                {
                  key: "pay",
                  label: paymentMethod,
                  onRemove: () => register.setQuery({ paymentMethod: null }),
                },
              ]
            : []),
          ...(paymentStatus
            ? [
                {
                  key: "paid",
                  label: paymentStatus,
                  onRemove: () => register.setQuery({ paymentStatus: null }),
                },
              ]
            : []),
          ...(prescription
            ? [
                {
                  key: "rx",
                  label: prescription,
                  onRemove: () => register.setQuery({ prescription: null }),
                },
              ]
            : []),
          ...(city
            ? [{ key: "city", label: city, onRemove: () => register.setQuery({ city: null }) }]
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
        ]}
        onClear={() =>
          register.setQuery({
            status: null,
            paymentMethod: null,
            paymentStatus: null,
            deliveryType: null,
            prescription: null,
            preset: "this-month",
            from: dateRange("this-month", today).from,
            to: dateRange("this-month", today).to,
            city: null,
            minPayable: null,
            maxPayable: null,
            q: null,
          })
        }
      />

      <Box className="overflow-hidden rounded-md border border-line bg-paper shadow-sm">
        {orders.length === 0 && !list.isError ? (
          <Box className="px-6 py-12 text-center">
            <Box className="mx-auto mb-3 grid h-11 w-11 place-items-center rounded-xl bg-wash text-mid">
              <IconTruck size={22} />
            </Box>
            <Text className="text-base font-bold text-dark">No online orders waiting</Text>
            <Text className="mt-1.5 text-13 text-muted">
              Customer orders ready for accept or reject appear here.
            </Text>
          </Box>
        ) : (
          <DataTable
            className="rounded-none border-0 shadow-none"
            rows={orders}
            rowKey={(row) => row.id}
            onRowActivate={(row) => navigate(`/online-orders/${row.id}`)}
            columns={[
              {
                key: "order",
                header: "Order",
                cellClassName: "font-bold whitespace-nowrap text-ink",
                render: (row) => (
                  <Button variant="link" asChild>
                    <Link to={`/online-orders/${row.id}`} title={row.id}>
                      {shortOrderId(row.id)}
                    </Link>
                  </Button>
                ),
              },
              {
                key: "customer",
                header: "Customer",
                render: (row) => (
                  <>
                    <Button variant="link" asChild>
                      <Link to={`/online-orders/${row.id}`}>{customerLabel(row)}</Link>
                    </Button>
                    {customerName(row) ? (
                      <Text as="span" className="mt-0.5 block text-xs text-muted">
                        {customerName(row)}
                      </Text>
                    ) : null}
                  </>
                ),
              },
              {
                key: "delivery",
                header: "Delivery",
                cellClassName: "text-ink-2",
                render: (row) => deliveryLabel(row.deliveryType),
              },
              {
                key: "payment",
                header: "Payment",
                cellClassName: "text-ink-2",
                render: (row) => paymentLabel(row.paymentMethod),
              },
              {
                key: "items",
                header: "Items",
                align: "right",
                cellClassName: "tabular-nums text-ink-2",
                render: (row) => row.lines.length,
              },
              {
                key: "payable",
                header: "Payable",
                align: "right",
                cellClassName: "font-bold whitespace-nowrap tabular-nums text-ink",
                render: (row) => money(row.payable),
              },
              {
                key: "status",
                header: "Status",
                render: (row) => <StatusPill status={row.status} />,
              },
              {
                key: "placed",
                header: "Placed",
                cellClassName: "whitespace-nowrap text-muted",
                render: (row) => <time dateTime={row.createdAt}>{formatWhen(row.createdAt)}</time>,
              },
            ]}
          />
        )}
      </Box>

      {orders.length > 0 ? (
        <Stack direction="row" align="center" className="mt-3 gap-2">
          <Text className="text-13 text-muted">
            {orders.length} order{orders.length === 1 ? "" : "s"} in queue
          </Text>
        </Stack>
      ) : null}
    </Box>
  );
}
