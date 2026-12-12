import { useState, useEffect } from "react";
import { useAppDispatch, useAppSelector } from "@/store";
import { awaitingData } from "@/libs/types/asyncState";
import { fetchRiders, selectRiders } from "@/store/slices/riders";
import { Link } from "react-router-dom";
import { Box, Button, Heading, Text } from "@medmate/ui";
import { IconUsers } from "@/components/atoms/Icon";
import { PageBar } from "@/components/molecules/PageBar";
import { cn } from "@/libs/utils/className";
import {
  formatWhen,
  partnerLabel,
  statusLabel,
  statusTone,
  type RiderStatus,
  type RiderSummary,
} from "@/libs/utils/riders/model";
import { problemMessage } from "@/libs/utils/problemMessage";
import { RiderWorkRatesCard } from "./components/RiderWorkRatesCard/RiderWorkRatesCard";

const FILTERS: { value: RiderStatus | "all"; label: string }[] = [
  { value: "pending", label: "Pending" },
  { value: "approved", label: "Approved" },
  { value: "rejected", label: "Rejected" },
  { value: "incomplete", label: "Incomplete" },
  { value: "all", label: "All" },
];

function StatusPill({ status }: { status: string }) {
  return (
    <Text
      as="span"
      className={cn(
        "inline-flex items-center gap-1 rounded-full px-[9px] py-[3px] text-[11px] font-bold whitespace-nowrap",
        statusTone(status),
      )}
    >
      <Box className="inline-block h-1.5 w-1.5 shrink-0 rounded-full bg-current" />
      {statusLabel(status)}
    </Text>
  );
}

function riderName(row: RiderSummary) {
  return row.name?.trim() || "Rider";
}

export function RidersPage() {
  const [page, setPage] = useState(1);
  const [status, setStatus] = useState<RiderStatus | "all">("all");
  const dispatch = useAppDispatch();
  const list = useAppSelector(selectRiders);
  useEffect(() => {
    void dispatch(
      fetchRiders({
        page,
        size: 25,
        status: status === "all" ? undefined : status,
      }),
    );
  }, [dispatch, page, status]);
  const rows = list.data?.riders ?? [];
  const total = list.data?.total ?? 0;

  return (
    <Box className="mx-auto max-w-[1680px]">
      <Box className="mb-4">
        <Heading level={2}>Riders</Heading>
        <Text className="text-[13px] text-muted">
          Review delivery partners and MedMate riders before they can go online
        </Text>
      </Box>
      <RiderWorkRatesCard />

      <div className="mb-4 flex flex-wrap gap-2" role="group" aria-label="Rider status">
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
            onClick={() => {
              setStatus(filter.value);
              setPage(1);
            }}
          >
            {filter.label}
          </button>
        ))}
      </div>

      {list.status === "failed" ? (
        <Text className="mb-3 text-[12.5px] font-bold text-rose">
          {problemMessage(list.error, "Could not load riders")}
        </Text>
      ) : null}

      {awaitingData(list) && !list.data ? (
        <Text className="text-[13.5px] text-muted">Loading riders</Text>
      ) : (
        <Box className="overflow-hidden rounded-md border border-line bg-paper shadow-sm">
          {rows.length === 0 && list.status !== "failed" ? (
            <Box className="px-6 py-12 text-center">
              <Box className="mx-auto mb-3 grid h-11 w-11 place-items-center rounded-xl bg-wash text-mid">
                <IconUsers size={22} />
              </Box>
              <Text className="text-[15px] font-bold text-dark">
                {status === "all"
                  ? "No riders yet."
                  : status === "pending"
                    ? "No riders are waiting."
                    : "No riders match this filter."}
              </Text>
              <Text className="mt-1.5 text-[13px] text-muted">
                Submitted rider profiles show up here while a decision is still open.
              </Text>
            </Box>
          ) : (
            <Box className="overflow-x-auto">
              <table className="w-full border-separate border-spacing-0 text-[13.5px]">
                <thead>
                  <tr>
                    {["Rider", "Phone", "Partner", "Status", "Orders", "Submitted"].map(
                      (heading) => (
                        <th
                          key={heading}
                          className="bg-wash-2 px-3.5 py-[11px] text-left text-[10.5px] font-bold tracking-[0.07em] whitespace-nowrap text-muted uppercase"
                        >
                          {heading}
                        </th>
                      ),
                    )}
                  </tr>
                </thead>
                <tbody>
                  {rows.map((row) => (
                    <tr key={row.accountId} className="hover:bg-wash-2/70">
                      <td className="border-t border-line px-3.5 py-[11px]">
                        <Button variant="link" asChild>
                          <Link to={`/riders/${row.accountId}`}>{riderName(row)}</Link>
                        </Button>
                      </td>
                      <td className="border-t border-line px-3.5 py-[11px] whitespace-nowrap text-ink-2">
                        {row.phone}
                      </td>
                      <td className="border-t border-line px-3.5 py-[11px] text-ink-2">
                        {partnerLabel(row.partnerType)}
                      </td>
                      <td className="border-t border-line px-3.5 py-[11px]">
                        <StatusPill status={row.verificationStatus} />
                      </td>
                      <td className="border-t border-line px-3.5 py-[11px] whitespace-nowrap tabular-nums text-ink-2">
                        {row.completedOrders}
                      </td>
                      <td className="border-t border-line px-3.5 py-[11px] whitespace-nowrap text-muted">
                        {row.submittedAt ? (
                          <time dateTime={row.submittedAt}>{formatWhen(row.submittedAt)}</time>
                        ) : (
                          "—"
                        )}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </Box>
          )}
          {total > 0 ? (
            <PageBar
              page={list.data?.page ?? page}
              size={list.data?.size ?? 25}
              total={total}
              onPage={setPage}
            />
          ) : null}
        </Box>
      )}
    </Box>
  );
}
