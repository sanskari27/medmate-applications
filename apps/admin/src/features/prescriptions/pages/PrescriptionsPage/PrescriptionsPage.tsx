import { useState } from "react";
import { Link } from "react-router-dom";
import { EmptyState } from "@/components/feedback/EmptyState";
import { Stack } from "@/components/ui/Stack";
import { Text } from "@/components/ui/Text";
import { formatWhen, statusLabel } from "../../model";
import { problemMessage } from "../../problemMessage";
import { useListPrescriptionsQuery } from "../../services/prescriptions.api";
import type { PrescriptionStatus, PrescriptionSummary } from "../../types";

const FILTERS: { value: PrescriptionStatus | "all"; label: string }[] = [
  { value: "pending", label: "Pending" },
  { value: "approved", label: "Approved" },
  { value: "rejected", label: "Rejected" },
  { value: "all", label: "All" },
];

function PrescriptionRow({ row }: { row: PrescriptionSummary }) {
  return (
    <Link
      to={`/prescriptions/${row.id}`}
      aria-label={row.customerPhone}
      className="grid gap-2 rounded-lg border border-line bg-paper px-4 py-3.5 transition-colors hover:border-mid sm:grid-cols-[minmax(0,1fr)_auto] sm:items-center"
    >
      <span className="min-w-0">
        <Text className="truncate text-[15px] font-bold text-dark">{row.customerPhone}</Text>
        <Text variant="muted" className="mt-0.5">
          {row.fileName}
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

export function PrescriptionsPage() {
  const [status, setStatus] = useState<PrescriptionStatus | "all">("pending");
  const list = useListPrescriptionsQuery(status);

  return (
    <Stack className="gap-3">
      <div className="flex flex-wrap gap-2" role="group" aria-label="Prescription status">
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
          {problemMessage(list.error, "Could not load prescriptions")}
        </Text>
      ) : null}
      {list.isLoading ? (
        <Text className="text-[13.5px] text-muted">Loading prescriptions</Text>
      ) : null}
      {!list.isLoading && !list.isError && (list.data?.uploads.length ?? 0) === 0 ? (
        <EmptyState
          title={
            status === "pending"
              ? "No prescriptions are waiting."
              : "No prescriptions match this filter."
          }
          body="Customers upload a PDF or photo. A pharmacist approves the medicines that are in stock."
        />
      ) : null}
      {!list.isLoading && !list.isError && (list.data?.uploads.length ?? 0) > 0 ? (
        <Stack className="gap-3">
          {list.data?.uploads.map((row) => (
            <PrescriptionRow key={row.id} row={row} />
          ))}
        </Stack>
      ) : null}
    </Stack>
  );
}
