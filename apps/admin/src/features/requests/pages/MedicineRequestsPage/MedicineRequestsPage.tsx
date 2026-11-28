import { useState } from "react";
import { Link } from "react-router-dom";
import { EmptyState } from "@/components/feedback/EmptyState";
import { Stack } from "@/components/ui/Stack";
import { Text } from "@/components/ui/Text";
import { formatWhen, statusLabel } from "../../model";
import { problemMessage } from "../../problemMessage";
import { useListMedicineRequestsQuery } from "../../services/requests.api";
import type { MedicineRequestSummary, RequestStatus } from "../../types";

const FILTERS: { value: RequestStatus | "all"; label: string }[] = [
  { value: "pending", label: "Pending" },
  { value: "completed", label: "Completed" },
  { value: "rejected", label: "Rejected" },
  { value: "all", label: "All" },
];

function RequestRow({ row }: { row: MedicineRequestSummary }) {
  return (
    <Link
      to={`/medicine-requests/${row.id}`}
      aria-label={row.name}
      className="grid gap-2 rounded-lg border border-line bg-paper px-4 py-3.5 transition-colors hover:border-mid sm:grid-cols-[minmax(0,1fr)_auto] sm:items-center"
    >
      <span className="min-w-0">
        <Text className="truncate text-[15px] font-bold text-dark">
          {row.name} × {row.qty}
        </Text>
        <Text variant="muted" className="mt-0.5">
          {row.customerPhone}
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

export function MedicineRequestsPage() {
  const [status, setStatus] = useState<RequestStatus | "all">("pending");
  const list = useListMedicineRequestsQuery(status);

  return (
    <Stack className="gap-3">
      <div className="flex flex-wrap gap-2" role="group" aria-label="Request status">
        {FILTERS.map((filter) => (
          <button
            key={filter.value}
            type="button"
            aria-pressed={status === filter.value}
            className={
              status === filter.value
                ? "rounded-full bg-mid px-3 py-1.5 text-[12.5px] font-bold text-white"
                : "rounded-full border border-line bg-paper px-3 py-1.5 text-[12.5px] font-bold text-ink-2"
            }
            onClick={() => setStatus(filter.value)}
          >
            {filter.label}
          </button>
        ))}
      </div>
      {list.isError ? (
        <Text className="text-[13.5px] font-bold text-rose">
          {problemMessage(list.error, "Could not load requests")}
        </Text>
      ) : null}
      {list.isLoading ? <Text className="text-[13.5px] text-muted">Loading requests</Text> : null}
      {!list.isLoading && !list.isError && (list.data?.requests.length ?? 0) === 0 ? (
        <EmptyState
          title={
            status === "pending" ? "No requests are waiting." : "No requests match this filter."
          }
          body="Customers ask MedMate to source a medicine. A pharmacist attaches a stocked medicine or rejects the request."
        />
      ) : null}
      {!list.isLoading && !list.isError && (list.data?.requests.length ?? 0) > 0 ? (
        <Stack className="gap-3">
          {list.data?.requests.map((row) => (
            <RequestRow key={row.id} row={row} />
          ))}
        </Stack>
      ) : null}
    </Stack>
  );
}
