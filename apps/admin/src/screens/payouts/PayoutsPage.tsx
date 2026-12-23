import { useEffect, useState } from "react";
import {
  Box,
  Button,
  ConfirmDialog,
  DataTable,
  DateFields,
  Field,
  FilterField,
  Heading,
  Input,
  Select,
  Stack,
  Text,
} from "@medmate/ui";
import { useAppDispatch, useAppSelector } from "@/store";
import {
  exportPayouts,
  fetchPayouts,
  fetchPayoutShops,
  payPayouts,
  selectPayoutExport,
  selectPayoutPay,
  selectPayouts,
  selectPayoutShops,
} from "@/store/slices/payouts";
import { PageBar } from "@/components/molecules/PageBar";
import { awaitingData } from "@/libs/types/asyncState";
import type { PayoutFilters } from "@/libs/types/payouts";
import { downloadCsv } from "@/libs/utils/downloadCsv";
import { formatWhen, money, shortId } from "@/libs/utils/orders/model";
import { problemMessage } from "@/libs/utils/problemMessage";
import { sumRupees } from "@/libs/utils/rupees";

const PAGE_SIZE = 25;
const REFERENCE_LIMIT = 100;

function countLabel(count: number): string {
  return count === 1 ? "1 payout" : `${count} payouts`;
}

export function PayoutsPage() {
  const dispatch = useAppDispatch();
  const list = useAppSelector(selectPayouts);
  const shops = useAppSelector(selectPayoutShops);
  const busy = useAppSelector(selectPayoutPay).status === "loading";
  const exporting = useAppSelector(selectPayoutExport).status === "loading";
  const [filters, setFilters] = useState<PayoutFilters>({
    pharmacyId: "",
    status: "",
    from: "",
    to: "",
  });
  const [page, setPage] = useState(1);
  const [selected, setSelected] = useState<string[]>([]);
  const [reference, setReference] = useState("");
  const [confirming, setConfirming] = useState(false);
  const [notice, setNotice] = useState<string | null>(null);
  const [failure, setFailure] = useState<string | null>(null);
  useEffect(() => {
    void dispatch(fetchPayoutShops());
  }, [dispatch]);
  useEffect(() => {
    void dispatch(fetchPayouts({ ...filters, page, size: PAGE_SIZE }));
  }, [dispatch, filters, page]);

  const rows = list.data?.payouts ?? [];
  const due = rows.filter((row) => row.status === "due");
  // Only rows on the screen can be paid, so the total always matches what staff see.
  const chosen = due.filter((row) => selected.includes(row.id));
  const total = money(sumRupees(chosen.map((row) => row.net)));
  const allChosen = due.length > 0 && chosen.length === due.length;

  function change(next: Partial<PayoutFilters>) {
    setFilters((current) => ({ ...current, ...next }));
    turnTo(1);
  }

  function turnTo(next: number) {
    setPage(next);
    setSelected([]);
    setNotice(null);
    setFailure(null);
  }

  function toggle(id: string) {
    setSelected((ids) => (ids.includes(id) ? ids.filter((item) => item !== id) : [...ids, id]));
  }

  async function exportList() {
    setFailure(null);
    try {
      downloadCsv("pharmacy-payouts.csv", await dispatch(exportPayouts(filters)).unwrap());
    } catch (error) {
      setFailure(problemMessage(error, "Could not export the payouts"));
    }
  }

  async function pay() {
    setNotice(null);
    setFailure(null);
    try {
      const paid = await dispatch(
        payPayouts({ ids: chosen.map((row) => row.id), reference: reference.trim() }),
      ).unwrap();
      turnTo(1);
      setReference("");
      setNotice(`${countLabel(paid.count)} marked as paid. Total ${money(paid.total)}.`);
    } catch (error) {
      setFailure(problemMessage(error, "Could not mark these payouts as paid"));
    }
    setConfirming(false);
  }

  return (
    <Box className="mx-auto max-w-[1680px]">
      <Box className="mb-4 flex flex-wrap items-start justify-between gap-3">
        <Box>
          <Heading level={2}>Payouts</Heading>
          <Text className="text-[13px] text-muted">
            What MedMate owes each pharmacy for delivered online orders
          </Text>
        </Box>
        <Button type="button" variant="line" disabled={exporting} onClick={() => void exportList()}>
          Export CSV
        </Button>
      </Box>

      <Box className="mb-4 flex flex-wrap items-end gap-3">
        <FilterField label="Pharmacy">
          <Select
            value={filters.pharmacyId}
            onChange={(event) => change({ pharmacyId: event.target.value })}
          >
            <option value="">All pharmacies</option>
            {shops.data?.map((shop) => (
              <option key={shop.pharmacyId} value={shop.pharmacyId}>
                {shop.name ?? shop.phone}
              </option>
            ))}
          </Select>
        </FilterField>
        <FilterField label="Status">
          <Select
            value={filters.status}
            onChange={(event) => change({ status: event.target.value as PayoutFilters["status"] })}
          >
            <option value="">Any status</option>
            <option value="due">Due</option>
            <option value="paid">Paid</option>
          </Select>
        </FilterField>
        <DateFields
          from={filters.from}
          to={filters.to}
          onFrom={(from) => change({ from })}
          onTo={(to) => change({ to })}
        />
      </Box>

      {[
        shops.status === "failed" ? shops.error : null,
        list.status === "failed" ? list.error : null,
        failure,
      ].map((message, index) =>
        message ? (
          <Text key={index} className="mb-3 text-[12.5px] font-bold text-rose">
            {message}
          </Text>
        ) : null,
      )}
      {notice ? <Text className="mb-3 text-[13px] font-bold text-mid">{notice}</Text> : null}

      {awaitingData(list) ? <Text variant="muted">Loading payouts</Text> : null}
      {list.data ? (
        <Stack className="gap-3">
          <Text className="text-[13.5px] text-ink-2">
            {filters.pharmacyId ? "Due to this pharmacy" : "Due to all pharmacies"}{" "}
            <b className="tabular-nums">{money(list.data.due)}</b>
          </Text>
          {chosen.length > 0 ? (
            <Box className="flex flex-wrap items-end gap-3 rounded-md border border-line bg-paper p-4 shadow-sm">
              <Text className="mb-2 text-[13.5px] font-bold text-ink">
                {`${chosen.length} chosen · ${total}`}
              </Text>
              <Field label="Payment reference" htmlFor="payout-reference">
                <Input
                  id="payout-reference"
                  value={reference}
                  maxLength={REFERENCE_LIMIT}
                  onChange={(event) => setReference(event.target.value)}
                />
              </Field>
              <Button
                type="button"
                disabled={reference.trim().length === 0}
                onClick={() => setConfirming(true)}
              >
                Mark as paid
              </Button>
            </Box>
          ) : null}
          <Box className="overflow-hidden rounded-md border border-line bg-paper shadow-sm">
            <DataTable
              className="rounded-none border-0 shadow-none"
              rows={rows}
              rowKey={(row) => row.id}
              empty="No payouts match."
              columns={[
                {
                  key: "choose",
                  header: (
                    <input
                      type="checkbox"
                      aria-label="Choose all due payouts"
                      checked={allChosen}
                      disabled={due.length === 0}
                      onChange={() => setSelected(allChosen ? [] : due.map((row) => row.id))}
                    />
                  ),
                  render: (row) =>
                    row.status === "due" ? (
                      <input
                        type="checkbox"
                        aria-label={`Choose payout for order ${shortId(row.orderId)}`}
                        checked={selected.includes(row.id)}
                        onChange={() => toggle(row.id)}
                      />
                    ) : null,
                },
                {
                  key: "delivered",
                  header: "Delivered",
                  cellClassName: "whitespace-nowrap",
                  render: (row) => (
                    <time dateTime={row.deliveredAt}>{formatWhen(row.deliveredAt)}</time>
                  ),
                },
                {
                  key: "pharmacy",
                  header: "Pharmacy",
                  render: (row) => row.pharmacy || "—",
                },
                {
                  key: "order",
                  header: "Order",
                  cellClassName: "font-mono",
                  render: (row) => <span title={row.orderId}>{shortId(row.orderId)}</span>,
                },
                {
                  key: "gross",
                  header: "Goods",
                  align: "right",
                  cellClassName: "tabular-nums",
                  render: (row) => money(row.gross),
                },
                {
                  key: "returned",
                  header: "Returned",
                  align: "right",
                  cellClassName: "tabular-nums",
                  render: (row) => money(row.returned),
                },
                {
                  key: "commission",
                  header: "Commission",
                  align: "right",
                  cellClassName: "tabular-nums",
                  render: (row) => money(row.commission),
                },
                {
                  key: "net",
                  header: "To pay",
                  align: "right",
                  cellClassName: "font-bold tabular-nums",
                  render: (row) => money(row.net),
                },
                {
                  key: "status",
                  header: "Status",
                  render: (row) =>
                    row.paidAt ? (
                      <>
                        <Text>Paid {formatWhen(row.paidAt)}</Text>
                        <Text variant="muted">{row.reference}</Text>
                      </>
                    ) : (
                      "Due"
                    ),
                },
              ]}
            />
            {list.data.total > 0 ? (
              <PageBar
                page={list.data.page}
                size={list.data.size}
                total={list.data.total}
                onPage={turnTo}
              />
            ) : null}
          </Box>
        </Stack>
      ) : null}
      {confirming ? (
        <ConfirmDialog
          title={`Mark ${countLabel(chosen.length)} as paid?`}
          body={`Total ${total}, reference ${reference.trim()}. Continue only after the money is sent. This cannot be undone.`}
          tone="caution"
          busy={busy}
          onClose={() => setConfirming(false)}
        >
          <Button
            type="button"
            variant="ghost"
            disabled={busy}
            onClick={() => setConfirming(false)}
          >
            Go back
          </Button>
          <Button type="button" variant="gold" disabled={busy} onClick={() => void pay()}>
            Mark as paid
          </Button>
        </ConfirmDialog>
      ) : null}
    </Box>
  );
}
