import { useState, useEffect } from "react";
import { useAppDispatch, useAppSelector } from "@/store";
import { awaitingData } from "@/libs/types/asyncState";
import { fetchApplications, selectApplications } from "@/store/slices/reviews";
import { Link } from "react-router-dom";
import { EmptyState } from "@/components/molecules/EmptyState";
import { PageBar } from "@/components/molecules/PageBar";
import { Stack, Text } from "@medmate/ui";
import { formatWhen, stageLabel } from "@/libs/utils/reviews/reviewModel";
import { problemMessage } from "@/libs/utils/problemMessage";
import type { ApplicationSummary } from "@/libs/types/reviews";

function ApplicationRow({ row }: { row: ApplicationSummary }) {
  return (
    <Link
      to={`/reviews/${row.pharmacyId}`}
      aria-label={row.live ? `${row.name}. Live, recheck` : row.name}
      className="grid gap-2 rounded-lg border border-line bg-paper px-4 py-3.5 transition-colors hover:border-mid sm:grid-cols-[minmax(0,1fr)_auto] sm:items-center"
    >
      <span className="min-w-0">
        <Text className="truncate text-[15px] font-bold text-dark">{row.name}</Text>
        <Text variant="muted" className="mt-0.5">
          {row.phone}
        </Text>
      </span>
      <span className="flex flex-wrap items-center gap-2 sm:justify-end">
        {row.live ? (
          <Text
            as="span"
            className="rounded-full bg-amber-bg px-2.5 py-1 text-[11px] font-bold tracking-wide text-gold-d uppercase"
          >
            Live, recheck
          </Text>
        ) : null}
        <Text
          as="span"
          className="rounded-full bg-wash px-2.5 py-1 text-[11px] font-bold tracking-wide text-dark uppercase"
        >
          {stageLabel(row.status)}
        </Text>
        {row.submittedAt ? (
          <time dateTime={row.submittedAt} className="text-[12.5px] text-muted">
            {formatWhen(row.submittedAt)}
          </time>
        ) : (
          <Text as="span" variant="muted">
            —
          </Text>
        )}
      </span>
    </Link>
  );
}

export function ReviewsPage() {
  const [page, setPage] = useState(1);
  const dispatch = useAppDispatch();
  const list = useAppSelector(selectApplications);
  useEffect(() => {
    void dispatch(fetchApplications({ page, size: 25 }));
  }, [dispatch, page]);

  if (list.status === "failed") {
    return (
      <Text className="text-[13.5px] font-bold text-rose">
        {problemMessage(list.error, "Could not load applications")}
      </Text>
    );
  }
  if (awaitingData(list)) {
    return <Text className="text-[13.5px] text-muted">Loading applications</Text>;
  }

  const rows = list.data?.applications ?? [];
  if (rows.length === 0) {
    return (
      <EmptyState
        title="No applications are waiting for review."
        body="Submitted pharmacies show up here while a decision is still open."
      />
    );
  }

  return (
    <Stack className="gap-3">
      {rows.map((row) => (
        <ApplicationRow key={row.pharmacyId} row={row} />
      ))}
      <PageBar
        page={list.data?.page ?? page}
        size={list.data?.size ?? 25}
        total={list.data?.total ?? rows.length}
        onPage={setPage}
      />
    </Stack>
  );
}
