import { useState, useEffect } from "react";
import { useAppDispatch, useAppSelector } from "@/store";
import { awaitingData } from "@/libs/types/asyncState";
import { fetchMedicineRequests, selectMedicineRequests } from "@/store/slices/medicineRequests";
import { Link, useNavigate } from "react-router-dom";
import { Box, Button, DataTable, Heading, Stack, Text } from "@medmate/ui";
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
import type { RequestStatus } from "@/libs/types/medicineRequests";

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
  const navigate = useNavigate();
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
            <DataTable
              className="rounded-none border-0 shadow-none"
              rows={requests}
              rowKey={(row) => row.id}
              onRowActivate={(row) => navigate(`/medicine-requests/${row.id}`)}
              columns={[
                {
                  key: "medicine",
                  header: "Medicine",
                  render: (row) => (
                    <Button variant="link" asChild>
                      <Link to={`/medicine-requests/${row.id}`}>{row.name}</Link>
                    </Button>
                  ),
                },
                {
                  key: "customer",
                  header: "Customer",
                  cellClassName: "text-ink-2",
                  render: (row) => row.customerPhone,
                },
                {
                  key: "need",
                  header: "Need",
                  cellClassName: "text-ink-2",
                  render: (row) => prescriptionNeedLabel(row.prescription),
                },
                {
                  key: "timing",
                  header: "Timing",
                  cellClassName: "text-ink-2",
                  render: (row) => timingLabel(row.timing),
                },
                {
                  key: "qty",
                  header: "Qty",
                  align: "right",
                  cellClassName: "tabular-nums text-ink-2",
                  render: (row) => row.qty,
                },
                {
                  key: "status",
                  header: "Status",
                  render: (row) => <StatusPill status={row.status} />,
                },
                {
                  key: "requested",
                  header: "Requested",
                  cellClassName: "whitespace-nowrap text-muted",
                  render: (row) => (
                    <time dateTime={row.createdAt}>{formatWhen(row.createdAt)}</time>
                  ),
                },
              ]}
            />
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
