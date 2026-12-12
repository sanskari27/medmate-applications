import { useState, useEffect } from "react";
import { useAppDispatch, useAppSelector } from "@/store";
import { awaitingData } from "@/libs/types/asyncState";
import { fetchPrescriptions, selectPrescriptions } from "@/store/slices/prescriptions";
import { Link } from "react-router-dom";
import { Box, Button, Heading, Stack, Text } from "@medmate/ui";
import { IconRx } from "@/components/atoms/Icon";
import { cn } from "@/libs/utils/className";
import { formatWhen, statusLabel, statusTone } from "@/libs/utils/prescriptions/model";
import { problemMessage } from "@/libs/utils/problemMessage";
import type { PrescriptionStatus, PrescriptionSummary } from "@/libs/types/prescriptions";

const FILTERS: { value: PrescriptionStatus | "all"; label: string }[] = [
  { value: "pending", label: "Pending" },
  { value: "approved", label: "Approved" },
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

export function PrescriptionsPage() {
  const [status, setStatus] = useState<PrescriptionStatus | "all">("pending");
  const dispatch = useAppDispatch();
  const list = useAppSelector(selectPrescriptions);
  useEffect(() => {
    void dispatch(fetchPrescriptions(status));
  }, [dispatch, status]);
  const uploads = list.data?.uploads ?? [];

  return (
    <Box className="mx-auto max-w-[1680px]">
      <Box className="mb-4">
        <Heading level={2}>Prescription uploads</Heading>
        <Text className="text-[13px] text-muted">
          Approve stocked medicines from customer prescription uploads
        </Text>
      </Box>
      <div className="mb-4 flex flex-wrap gap-2" role="group" aria-label="Prescription status">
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
          {problemMessage(list.error, "Could not load prescriptions")}
        </Text>
      ) : null}

      {awaitingData(list) && !list.data ? (
        <Text className="text-[13.5px] text-muted">Loading prescriptions</Text>
      ) : (
        <Box className="overflow-hidden rounded-md border border-line bg-paper shadow-sm">
          {uploads.length === 0 && list.status !== "failed" ? (
            <Box className="px-6 py-12 text-center">
              <Box className="mx-auto mb-3 grid h-11 w-11 place-items-center rounded-xl bg-wash text-mid">
                <IconRx size={22} />
              </Box>
              <Text className="text-[15px] font-bold text-dark">
                {status === "pending"
                  ? "No prescriptions are waiting."
                  : "No prescriptions match this filter."}
              </Text>
              <Text className="mt-1.5 text-[13px] text-muted">
                Customers upload a PDF or photo. A pharmacist approves the medicines that are in
                stock.
              </Text>
            </Box>
          ) : (
            <Box className="overflow-x-auto">
              <table className="w-full border-separate border-spacing-0 text-[13.5px]">
                <thead>
                  <tr>
                    {["Customer", "File", "Status", "Uploaded"].map((heading) => (
                      <th
                        key={heading}
                        className="bg-wash-2 px-3.5 py-[11px] text-left text-[10.5px] font-bold tracking-[0.07em] whitespace-nowrap text-muted uppercase"
                      >
                        {heading}
                      </th>
                    ))}
                  </tr>
                </thead>
                <tbody>
                  {uploads.map((row: PrescriptionSummary) => (
                    <tr key={row.id} className="hover:bg-wash-2/70">
                      <td className="border-t border-line px-3.5 py-[11px]">
                        <Button variant="link" asChild>
                          <Link to={`/prescriptions/${row.id}`}>{row.customerPhone}</Link>
                        </Button>
                      </td>
                      <td className="border-t border-line px-3.5 py-[11px]">
                        <Text
                          as="span"
                          className="inline-flex max-w-[280px] items-center truncate rounded-xs border border-line-2 bg-paper px-[7px] py-0.5 font-mono text-[10.5px] font-bold text-ink-2"
                          title={row.fileName}
                        >
                          {row.fileName}
                        </Text>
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

      {uploads.length > 0 ? (
        <Stack direction="row" align="center" className="mt-3 gap-2">
          <Text className="text-[12.5px] text-muted">
            {uploads.length} prescription{uploads.length === 1 ? "" : "s"} in this view
          </Text>
        </Stack>
      ) : null}
    </Box>
  );
}
