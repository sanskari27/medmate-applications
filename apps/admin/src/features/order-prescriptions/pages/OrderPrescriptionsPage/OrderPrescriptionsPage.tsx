import { useState } from "react";
import { Link } from "react-router-dom";
import { EmptyState } from "@/components/feedback/EmptyState";
import { Stack } from "@/components/ui/Stack";
import { Text } from "@/components/ui/Text";
import { filterLabel, formatWhen, money, statusLabel } from "../../model";
import { problemMessage } from "../../problemMessage";
import { useListOrderPrescriptionsQuery } from "../../services/orderPrescriptions.api";
import type { OrderPrescriptionFilter, StaffOrder } from "../../types";

const FILTERS: OrderPrescriptionFilter[] = ["pending", "forwarded", "rejected", "all"];

function OrderRow({ row }: { row: StaffOrder }) {
  const phone = row.customer?.phone ?? row.address?.receiverPhone ?? "Unknown customer";
  return (
    <Link
      to={`/order-prescriptions/${row.id}`}
      aria-label={phone}
      className="grid gap-2 rounded-lg border border-line bg-paper px-4 py-3.5 transition-colors hover:border-mid sm:grid-cols-[minmax(0,1fr)_auto] sm:items-center"
    >
      <span className="min-w-0">
        <Text className="truncate text-[15px] font-bold text-dark">{phone}</Text>
        <Text variant="muted" className="mt-0.5">
          {row.lines.length} item{row.lines.length === 1 ? "" : "s"} · {money(row.payable)}
        </Text>
      </span>
      <span className="flex flex-wrap items-center gap-2 sm:justify-end">
        <Text
          as="span"
          className="rounded-full bg-wash px-2.5 py-1 text-[11px] font-bold tracking-wide text-dark uppercase"
        >
          {statusLabel(row.status)}
        </Text>
        <time dateTime={row.createdAt} className="text-[12.5px] text-muted">
          {formatWhen(row.createdAt)}
        </time>
      </span>
    </Link>
  );
}

export function OrderPrescriptionsPage() {
  const [status, setStatus] = useState<OrderPrescriptionFilter>("pending");
  const list = useListOrderPrescriptionsQuery(status);

  return (
    <Stack className="gap-3">
      <div className="flex flex-wrap gap-2" role="group" aria-label="Order prescription status">
        {FILTERS.map((filter) => (
          <button
            key={filter}
            type="button"
            aria-pressed={status === filter}
            className={
              status === filter
                ? "rounded-full bg-mid px-3 py-1.5 text-[12.5px] font-bold text-white"
                : "rounded-full border border-line bg-paper px-3 py-1.5 text-[12.5px] font-bold text-ink-2"
            }
            onClick={() => setStatus(filter)}
          >
            {filterLabel(filter)}
          </button>
        ))}
      </div>
      {list.isError ? (
        <Text className="text-[13.5px] font-bold text-rose">
          {problemMessage(list.error, "Could not load order prescriptions")}
        </Text>
      ) : null}
      {list.isLoading ? (
        <Text className="text-[13.5px] text-muted">Loading order prescriptions</Text>
      ) : null}
      {!list.isLoading && !list.isError && (list.data?.orders.length ?? 0) === 0 ? (
        <EmptyState
          title={
            status === "pending"
              ? "No order prescriptions are waiting."
              : "No order prescriptions match this filter."
          }
          body="Orders with prescription medicines appear here after checkout."
        />
      ) : null}
      <Stack className="gap-2">
        {(list.data?.orders ?? []).map((row) => (
          <OrderRow key={row.id} row={row} />
        ))}
      </Stack>
    </Stack>
  );
}
