import { Link } from "react-router-dom";
import { EmptyState } from "@/components/feedback/EmptyState";
import { Stack } from "@/components/ui/Stack";
import { Text } from "@/components/ui/Text";
import { formatWhen, money, statusLabel } from "../../model";
import { problemMessage } from "../../problemMessage";
import { useListPharmacyOrderPrescriptionsQuery } from "../../orderPrescriptions.api";
import type { StaffOrder } from "../../types";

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
  const list = useListPharmacyOrderPrescriptionsQuery();

  return (
    <Stack className="gap-3">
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
          title="No prescriptions are waiting for verification."
          body="Orders that need pharmacist verification show up here after admin approval."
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
