import { useEffect, useMemo, useState } from "react";
import { useNavigate, useParams } from "react-router-dom";
import { Box, Button, DataTable, FilterChip, Stack, Text } from "@medmate/ui";
import { IconPrint, IconRx, IconTruck } from "@/components/atoms/Icon";
import { FilterBar, SearchField } from "@/components/molecules/FilterBar/FilterBar";
import { StatStrip } from "@/components/molecules/StatStrip/StatStrip";
import { NameCell, TonePill, type PillTone } from "@/components/molecules/TonePill/TonePill";
import { displayPhone } from "@/libs/utils/phoneUtils";
import {
  canDecideOnlineOrders,
  deliveryLabel,
  itemSummary,
  matchesQuery,
  money,
  needsAction,
  needsRx,
  paymentLabel,
  relativeWhen,
  shortOrderId,
  showsRider,
  statusLabel,
  unitCount,
  unpaid,
} from "@/libs/utils/onlineOrdersUtils/model";
import { asyncView } from "@/libs/types/asyncState";
import { actionError, problemMessage } from "@/libs/utils/problemMessage";
import { saveServerCsv } from "@/libs/utils/csvUtils/csv";
import { PageActions } from "@/components/organisms/PageChrome/PageActions";
import { usePageChrome, usePageExport } from "@/components/organisms/PageChrome/PageChromeContext";
import { useAppDispatch, useAppSelector } from "@/store/hooks";
import { useAuthState } from "@/store/slices/auth";
import { loadInvoiceSettings, selectInvoiceSettings } from "@/store/slices/invoiceSettings";
import {
  decideOrder,
  loadOnlineOrder,
  loadOnlineOrders,
  loadOnlineOrdersOpen,
  loadPastOrders,
  selectOnlineOrder,
  selectOnlineOrderRows,
  selectOnlineOrderSave,
  selectOnlineOrders,
  selectOnlineOrdersOpen,
  selectOnlineOrdersOpening,
  selectPastOrders,
  setOnlineOrdersOpen,
} from "@/store/slices/onlineOrders";
import type { OnlineOrder } from "@/libs/utils/onlineOrdersUtils/types";
import { OrderDialog } from "./OrderDialog";

type DeskFilter = "all" | "action" | "unpaid";

// The history answer has no total. A full page means there may be more.
const PAST_PAGE = 50;

function orderStatusTone(status: string): PillTone {
  switch (status) {
    case "CONFIRMATION_PENDING":
    case "PRESCRIPTION_PENDING":
    case "PAYMENT_PENDING":
      return "amber";
    case "CANCELLED":
      return "rose";
    case "ASSIGNING_RIDER":
    case "RIDER_ASSIGNED":
    case "RIDER_ARRIVED_PHARMACY":
      return "green";
    default:
      return "gray";
  }
}

function paymentTone(method: string): PillTone {
  if (method === "COD" || method === "CASH_ON_DELIVERY") return "teal";
  if (method === "UPI" || method === "CARD") return "blue";
  return "gray";
}

function StatusPill({ status }: { status: string }) {
  return (
    <TonePill tone={orderStatusTone(status)} dot>
      {statusLabel(status)}
    </TonePill>
  );
}

function customerName(row: OnlineOrder) {
  return row.address?.receiverName ?? "Unknown customer";
}

function customerPhone(row: OnlineOrder) {
  return row.address?.receiverPhone ? displayPhone(row.address.receiverPhone) : null;
}

export function OnlineOrdersPage() {
  const { orderId } = useParams();
  const navigate = useNavigate();
  const { session } = useAuthState();
  const canDecide = canDecideOnlineOrders(
    session?.account.pharmacyRole,
    session?.account.permissions,
  );
  const dispatch = useAppDispatch();
  const list = asyncView(useAppSelector(selectOnlineOrders));
  const detail = asyncView(useAppSelector(selectOnlineOrder));
  const decision = asyncView(useAppSelector(selectOnlineOrderSave));
  const settings = asyncView(useAppSelector(selectInvoiceSettings));
  const [filter, setFilter] = useState<DeskFilter>("all");
  const [query, setQuery] = useState("");
  const past = asyncView(useAppSelector(selectPastOrders));
  const [pastPage, setPastPage] = useState<number | null>(null);
  const opening = asyncView(useAppSelector(selectOnlineOrdersOpening));
  const accepting = useAppSelector(selectOnlineOrdersOpen);
  const [tab, setTab] = useState<"details" | "invoice">("details");
  const [reason, setReason] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [openedId, setOpenedId] = useState<string | null>(orderId ?? null);

  usePageChrome("Online Orders", "Online orders until the rider picks up");
  usePageExport({
    run: () => saveServerCsv("online-orders.csv", "/api/v1/pharmacy/online-orders/export"),
  });

  useEffect(() => {
    function load() {
      void dispatch(loadOnlineOrders());
      void dispatch(loadOnlineOrdersOpen());
    }
    load();
    void dispatch(loadInvoiceSettings());
    const timer = window.setInterval(load, 10_000);
    return () => window.clearInterval(timer);
  }, [dispatch]);

  useEffect(() => {
    if (pastPage) void dispatch(loadPastOrders(pastPage));
  }, [dispatch, pastPage]);

  useEffect(() => {
    setOpenedId(orderId ?? null);
    setTab("details");
    setReason("");
    setError(null);
  }, [orderId]);

  useEffect(() => {
    if (!openedId) return;
    void dispatch(loadOnlineOrder(openedId));
  }, [dispatch, openedId]);

  const orders = useAppSelector(selectOnlineOrderRows);
  const pastRows = past.data ?? [];
  const actionCount = orders.filter((row) => needsAction(row.status)).length;
  const unpaidCount = orders.filter(unpaid).length;
  const rows = useMemo(
    () =>
      orders.filter((row) => {
        if (filter === "action" && !needsAction(row.status)) return false;
        if (filter === "unpaid" && !unpaid(row)) return false;
        return matchesQuery(row, query);
      }),
    [orders, filter, query],
  );

  const listed = openedId ? [...orders, ...pastRows].find((row) => row.id === openedId) : undefined;
  const order = detail.data?.id === openedId ? detail.data : listed;

  function open(row: OnlineOrder, nextTab: "details" | "invoice" = "details") {
    setTab(nextTab);
    setOpenedId(row.id);
    navigate(`/online-orders/${row.id}`);
  }

  function close() {
    setOpenedId(null);
    setReason("");
    setError(null);
    navigate("/online-orders");
  }

  async function accept(id: string) {
    setError(null);
    const result = await dispatch(
      decideOrder({
        id,
        body: { decision: "accept" },
        fallback: "Could not accept this order",
      }),
    );
    const fault = actionError(result, "Could not accept this order");
    if (fault) setError(fault);
  }

  async function reject(id: string) {
    setError(null);
    const result = await dispatch(
      decideOrder({
        id,
        body: { decision: "reject", reason: reason.trim() },
        fallback: "Could not reject this order",
      }),
    );
    const fault = actionError(result, "Could not reject this order");
    if (fault) setError(fault);
  }

  if (list.isLoading && !list.data) {
    return <Text className="text-sm text-muted">Loading online orders</Text>;
  }

  return (
    <Box className="mx-auto max-w-[1680px]">
      {canDecide ? (
        <PageActions>
          {accepting === true ? (
            <Button
              type="button"
              variant="secondary"
              disabled={opening.isLoading}
              onClick={() => void dispatch(setOnlineOrdersOpen(false))}
            >
              Stop online orders
            </Button>
          ) : null}
          {accepting === false ? (
            <Button
              type="button"
              disabled={opening.isLoading}
              onClick={() => void dispatch(setOnlineOrdersOpen(true))}
            >
              Start online orders
            </Button>
          ) : null}
        </PageActions>
      ) : null}
      {accepting === false ? (
        <Text className="mb-3 text-13 font-bold text-gold-d" role="status">
          Online orders are stopped. Customers cannot place new orders here.
        </Text>
      ) : null}
      {opening.isError && (accepting !== null || !list.isError) ? (
        <Text className="mb-3 text-13 font-bold text-rose" role="alert">
          {problemMessage(opening.error, "Could not change online orders")}
        </Text>
      ) : null}
      {list.isError ? (
        <Text className="mb-3 text-13 font-bold text-rose">
          {problemMessage(list.error, "Could not load online orders")}
        </Text>
      ) : null}

      <StatStrip
        items={[
          { label: "Waiting", value: String(orders.length), hint: "Until pickup" },
          {
            label: "Needs action",
            value: String(actionCount),
            hint: "Accept or reject",
            valueClass: actionCount > 0 ? "text-gold-d" : undefined,
            onClick: () => setFilter("action"),
          },
          {
            label: "Unpaid",
            value: String(unpaidCount),
            hint: "Still to collect",
            valueClass: unpaidCount > 0 ? "text-rose" : undefined,
            onClick: () => setFilter("unpaid"),
          },
        ]}
      />
      <FilterBar label="Order filters">
        <SearchField
          label="Search invoice, customer, phone"
          placeholder="Search invoice, customer, phone…"
          value={query}
          onChange={setQuery}
        />
        <Stack direction="row" wrap className="gap-1.5">
          {pastPage ? null : (
            <>
              <FilterChip pressed={filter === "all"} onClick={() => setFilter("all")}>
                All ({orders.length})
              </FilterChip>
              <FilterChip pressed={filter === "action"} onClick={() => setFilter("action")}>
                Needs action ({actionCount})
              </FilterChip>
              <FilterChip pressed={filter === "unpaid"} onClick={() => setFilter("unpaid")}>
                Unpaid ({unpaidCount})
              </FilterChip>
            </>
          )}
          <Button
            type="button"
            size="sm"
            variant="ghost"
            onClick={() => setPastPage(pastPage ? null : 1)}
          >
            {pastPage ? "Waiting orders" : "Past orders"}
          </Button>
        </Stack>
      </FilterBar>

      <Box className="overflow-hidden rounded-md border border-line bg-paper shadow-sm">
        {pastPage && past.isError ? (
          <Text className="px-6 py-12 text-center text-13 font-bold text-rose" role="alert">
            {problemMessage(past.error, "Could not load past orders")}
          </Text>
        ) : pastPage && past.isLoading ? (
          <Text className="px-6 py-12 text-center text-13 text-muted">Loading past orders</Text>
        ) : !pastPage && orders.length === 0 && !list.isError ? (
          <Box className="px-6 py-12 text-center">
            <Box className="mx-auto mb-3 grid h-11 w-11 place-items-center rounded-xl bg-wash text-mid">
              <IconTruck size={22} />
            </Box>
            <Text className="text-base font-bold text-dark">No online orders waiting</Text>
            <Text className="mt-1.5 text-13 text-muted">
              Orders stay here from checkout until the rider picks them up.
            </Text>
          </Box>
        ) : (
          <DataTable
            className="rounded-none border-0 shadow-none"
            rows={pastPage ? pastRows.filter((row) => matchesQuery(row, query)) : rows}
            rowKey={(row) => row.id}
            empty={pastPage && !query ? "No past orders yet." : "No orders match your search."}
            onRowActivate={(row) => open(row)}
            columns={[
              {
                key: "order",
                header: "Order",
                cellClassName: "font-bold whitespace-nowrap text-ink",
                render: (row) => (
                  <Stack direction="row" align="center" className="gap-1.5">
                    <Text as="span" title={row.id}>
                      {shortOrderId(row.id)}
                    </Text>
                    {needsRx(row) ? (
                      <TonePill tone="rose">
                        <IconRx size={11} /> Rx
                      </TonePill>
                    ) : null}
                  </Stack>
                ),
              },
              {
                key: "customer",
                header: "Customer",
                render: (row) => (
                  <NameCell
                    title={customerName(row)}
                    subtitle={`${relativeWhen(row.createdAt)}${customerPhone(row) ? ` · ${customerPhone(row)}` : ""}`}
                  />
                ),
              },
              {
                key: "items",
                header: "Items",
                render: (row) => (
                  <>
                    <Text className="text-ink">{unitCount(row)} units</Text>
                    <Text className="mt-0.5 max-w-[200px] truncate text-[11.5px] text-muted">
                      {itemSummary(row)}
                    </Text>
                  </>
                ),
              },
              {
                key: "payment",
                header: "Payment",
                cellClassName: "text-ink-2",
                render: (row) => (
                  <Stack direction="row" wrap className="gap-1.5">
                    <TonePill tone={paymentTone(row.paymentMethod)}>
                      {paymentLabel(row.paymentMethod)}
                    </TonePill>
                    {row.paymentStatus != null || unpaid(row) ? (
                      <TonePill tone={unpaid(row) ? "rose" : "green"}>
                        {unpaid(row) ? "Unpaid" : "Paid"}
                      </TonePill>
                    ) : null}
                  </Stack>
                ),
              },
              {
                key: "delivery",
                header: "Delivery",
                render: (row) => <TonePill tone="teal">{deliveryLabel(row.deliveryType)}</TonePill>,
              },
              {
                key: "status",
                header: "Status",
                render: (row) => (
                  <>
                    <StatusPill status={row.status} />
                    {showsRider(row.status) ? (
                      <Text className="mt-0.5 max-w-[180px] truncate text-[11.5px] text-muted">
                        {row.rider?.displayName?.trim() || "Rider"}
                        {row.rider?.phone ? ` · ${displayPhone(row.rider.phone)}` : ""}
                      </Text>
                    ) : null}
                  </>
                ),
              },
              {
                key: "amount",
                header: "Amount",
                align: "right",
                cellClassName: "font-extrabold whitespace-nowrap tabular-nums text-ink",
                render: (row) => money(row.payable),
              },
              {
                key: "actions",
                header: "",
                align: "right",
                render: (row) => (
                  <Stack direction="row" align="center" justify="end" className="gap-1.5">
                    {row.status === "CONFIRMATION_PENDING" && canDecide ? (
                      <>
                        <Button
                          type="button"
                          size="sm"
                          onClick={() => {
                            setReason("");
                            void accept(row.id);
                          }}
                        >
                          Accept
                        </Button>
                        <Button type="button" size="sm" variant="rose" onClick={() => open(row)}>
                          Reject
                        </Button>
                      </>
                    ) : null}
                    <Button
                      type="button"
                      size="sm"
                      variant="ghost"
                      aria-label="View and print invoice"
                      title="View & print invoice"
                      onClick={() => open(row, "invoice")}
                    >
                      <IconPrint size={16} />
                    </Button>
                  </Stack>
                ),
              },
            ]}
          />
        )}
      </Box>
      {pastPage ? (
        <Stack direction="row" align="center" justify="end" className="mt-3 gap-2">
          <Button
            type="button"
            size="sm"
            variant="ghost"
            disabled={pastPage === 1 || past.isLoading}
            onClick={() => setPastPage(pastPage - 1)}
          >
            Previous
          </Button>
          <Text className="text-13 text-muted">Page {pastPage}</Text>
          <Button
            type="button"
            size="sm"
            variant="ghost"
            disabled={pastRows.length < PAST_PAGE || past.isLoading}
            onClick={() => setPastPage(pastPage + 1)}
          >
            Next
          </Button>
        </Stack>
      ) : null}

      {order ? (
        <OrderDialog
          order={order}
          settings={settings.data}
          tab={tab}
          canDecide={canDecide}
          saving={decision.isLoading}
          error={
            error ??
            (detail.isError
              ? problemMessage(detail.error, "Could not load this online order")
              : null)
          }
          reason={reason}
          onReason={setReason}
          onTab={setTab}
          onClose={close}
          onAccept={() => void accept(order.id)}
          onReject={() => void reject(order.id)}
        />
      ) : openedId && detail.isError ? (
        <Text className="mt-3 text-13 font-bold text-rose">
          {problemMessage(detail.error, "Could not load this online order")}
        </Text>
      ) : null}
    </Box>
  );
}
