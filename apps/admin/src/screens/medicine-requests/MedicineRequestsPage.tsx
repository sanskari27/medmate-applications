import { useState, useEffect } from "react";
import { useAppDispatch, useAppSelector } from "@/store";
import { awaitingData } from "@/libs/types/asyncState";
import { fetchMedicineRequests, selectMedicineRequests } from "@/store/slices/medicineRequests";
import { Link } from "react-router-dom";
import { Box, Button, Heading, Stack, Text } from "@medmate/ui";
import { IconRx } from "@/components/atoms/Icon";
import { cn } from "@/libs/utils/className";
import {
  formatWhen,
  prescriptionNeedLabel,
  statusLabel,
  statusTone,
  timingLabel,
} from "@/libs/utils/medicineRequests/model";
import { problemMessage } from "@/libs/utils/problemMessage";
import type { MedicineRequestSummary, RequestStatus } from "@/libs/types/medicineRequests";

const FILTERS: { value: RequestStatus | "all"; label: string }[] = [
  { value: "pending", label: "Pending" },
  { value: "completed", label: "Completed" },
  { value: "rejected", label: "Rejected" },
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

export function MedicineRequestsPage() {
  const [status, setStatus] = useState<RequestStatus | "all">("pending");
  const dispatch = useAppDispatch();
  const list = useAppSelector(selectMedicineRequests);
  useEffect(() => {
    void dispatch(fetchMedicineRequests(status));
  }, [dispatch, status]);
  const requests = list.data?.requests ?? [];

  return (
    <Box className="mx-auto max-w-[1680px]">
      <Box className="mb-4">
        <Heading level={2}>Medicine requests</Heading>
        <Text className="text-[13px] text-muted">
          Source a stocked medicine for customers who could not find one
        </Text>
      </Box>
      <div className="mb-4 flex flex-wrap gap-2" role="group" aria-label="Request status">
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

      {list.status === "failed" ? (
        <Text className="mb-3 text-[12.5px] font-bold text-rose">
          {problemMessage(list.error, "Could not load requests")}
        </Text>
      ) : null}

      {awaitingData(list) && !list.data ? (
        <Text className="text-[13.5px] text-muted">Loading requests</Text>
      ) : (
        <Box className="overflow-hidden rounded-md border border-line bg-paper shadow-sm">
          {requests.length === 0 && list.status !== "failed" ? (
            <Box className="px-6 py-12 text-center">
              <Box className="mx-auto mb-3 grid h-11 w-11 place-items-center rounded-xl bg-wash text-mid">
                <IconRx size={22} />
              </Box>
              <Text className="text-[15px] font-bold text-dark">
                {status === "pending"
                  ? "No requests are waiting."
                  : "No requests match this filter."}
              </Text>
              <Text className="mt-1.5 text-[13px] text-muted">
                Customers ask MedMate to source a medicine. A pharmacist attaches a stocked medicine
                or rejects the request.
              </Text>
            </Box>
          ) : (
            <Box className="overflow-x-auto">
              <table className="w-full border-separate border-spacing-0 text-[13.5px]">
                <thead>
                  <tr>
                    {["Medicine", "Customer", "Need", "Timing", "Qty", "Status", "Requested"].map(
                      (heading) => (
                        <th
                          key={heading}
                          className={cn(
                            "bg-wash-2 px-3.5 py-[11px] text-[10.5px] font-bold tracking-[0.07em] whitespace-nowrap text-muted uppercase",
                            heading === "Qty" ? "text-right" : "text-left",
                          )}
                        >
                          {heading}
                        </th>
                      ),
                    )}
                  </tr>
                </thead>
                <tbody>
                  {requests.map((row: MedicineRequestSummary) => (
                    <tr key={row.id} className="hover:bg-wash-2/70">
                      <td className="border-t border-line px-3.5 py-[11px]">
                        <Button variant="link" asChild>
                          <Link to={`/medicine-requests/${row.id}`}>{row.name}</Link>
                        </Button>
                      </td>
                      <td className="border-t border-line px-3.5 py-[11px] text-ink-2">
                        {row.customerPhone}
                      </td>
                      <td className="border-t border-line px-3.5 py-[11px] text-ink-2">
                        {prescriptionNeedLabel(row.prescription)}
                      </td>
                      <td className="border-t border-line px-3.5 py-[11px] text-ink-2">
                        {timingLabel(row.timing)}
                      </td>
                      <td className="border-t border-line px-3.5 py-[11px] text-right tabular-nums text-ink-2">
                        {row.qty}
                      </td>
                      <td className="border-t border-line px-3.5 py-[11px]">
                        <StatusPill status={row.status} />
                      </td>
                      <td className="border-t border-line px-3.5 py-[11px] whitespace-nowrap text-muted">
                        <time dateTime={row.createdAt}>{formatWhen(row.createdAt)}</time>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </Box>
          )}
        </Box>
      )}

      {requests.length > 0 ? (
        <Stack direction="row" align="center" className="mt-3 gap-2">
          <Text className="text-[12.5px] text-muted">
            {requests.length} request{requests.length === 1 ? "" : "s"} in this view
          </Text>
        </Stack>
      ) : null}
    </Box>
  );
}
