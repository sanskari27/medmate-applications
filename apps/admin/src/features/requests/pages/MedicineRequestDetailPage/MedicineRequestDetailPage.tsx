import { useState, type FormEvent, type ReactNode } from "react";
import { Link, useParams } from "react-router-dom";
import { Box } from "@/components/ui/Box";
import { Button } from "@/components/ui/Button";
import { Field } from "@/components/ui/Field";
import { Heading } from "@/components/ui/Heading";
import { Input } from "@/components/ui/Input";
import { Stack } from "@/components/ui/Stack";
import { Text } from "@/components/ui/Text";
import { cn } from "@/utils/className";
import {
  formatWhen,
  prescriptionNeedLabel,
  statusLabel,
  statusTone,
  timingLabel,
} from "../../model";
import { problemMessage } from "../../problemMessage";
import {
  useDecideMedicineRequestMutation,
  useLazySearchRequestMedicinesQuery,
  useMedicineRequestDetailQuery,
} from "../../services/requests.api";
import type { StockedMedicine } from "../../types";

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

function Section({ title, children }: { title: string; children: ReactNode }) {
  return (
    <Box className="overflow-hidden rounded-md border border-line bg-paper shadow-sm">
      <Box className="border-b border-line px-[18px] py-[15px]">
        <Heading level={3} className="text-[15px]">
          {title}
        </Heading>
      </Box>
      <Box className="p-[18px]">{children}</Box>
    </Box>
  );
}

export function MedicineRequestDetailPage() {
  const { requestId = "" } = useParams();
  const detail = useMedicineRequestDetailQuery(requestId, { skip: requestId.length === 0 });
  const [searchMedicines, search] = useLazySearchRequestMedicinesQuery();
  const [decide, decision] = useDecideMedicineRequestMutation();
  const [query, setQuery] = useState("");
  const [chosen, setChosen] = useState<StockedMedicine | null>(null);
  const [reason, setReason] = useState("");
  const [error, setError] = useState<string | null>(null);
  const request = detail.data;
  const pending = request?.status === "pending";

  async function findMedicines(event: FormEvent) {
    event.preventDefault();
    setError(null);
    const result = await searchMedicines(query.trim());
    if ("error" in result) {
      setError(problemMessage(result.error, "Could not search medicines"));
    }
  }

  async function complete() {
    if (!chosen) return;
    setError(null);
    const result = await decide({
      id: requestId,
      body: { decision: "complete", productId: chosen.productId },
    });
    if ("error" in result)
      setError(problemMessage(result.error, "Could not complete this request"));
  }

  async function reject() {
    setError(null);
    const result = await decide({
      id: requestId,
      body: { decision: "reject", reason: reason.trim() },
    });
    if ("error" in result) setError(problemMessage(result.error, "Could not reject this request"));
  }

  if (detail.isError) {
    return (
      <Box className="mx-auto max-w-[1100px]">
        <Text className="text-[12.5px] font-bold text-rose">
          {problemMessage(detail.error, "Could not load this request")}
        </Text>
      </Box>
    );
  }

  if (detail.isLoading || !request) {
    return (
      <Box className="mx-auto max-w-[1100px]">
        <Text className="text-[13.5px] text-muted">Loading request</Text>
      </Box>
    );
  }

  const searched = search.data !== undefined;
  const matches = search.data?.medicines ?? [];

  return (
    <Box className="mx-auto max-w-[1100px]">
      <Box className="mb-4">
        <Button variant="ghost" asChild>
          <Link to="/medicine-requests">← Medicine requests</Link>
        </Button>
      </Box>

      <Box className="mb-1.5 flex flex-wrap items-baseline gap-2.5">
        <Text className="font-display text-[20px] font-extrabold text-dark">
          {request.name} × {request.qty}
        </Text>
        <StatusPill status={request.status} />
      </Box>
      <Text className="mb-5 text-[13px] text-muted">
        {request.customerPhone} · {prescriptionNeedLabel(request.prescription)} ·{" "}
        {timingLabel(request.timing)} · {formatWhen(request.createdAt)}
      </Text>

      <Stack className="gap-4">
        <Section title="Request">
          <Stack className="gap-1.5">
            <Text className="text-[13.5px] text-ink-2">{request.addressLine}</Text>
            <Text className="text-[13.5px] text-ink-2">Call {request.phone}</Text>
            {request.details ? (
              <Text className="mt-2 rounded-sm border border-line bg-wash-2 px-3 py-2.5 text-[13px] text-ink-2">
                {request.details}
              </Text>
            ) : null}
            {request.note ? (
              <Text className="text-[13px] text-muted">Note: {request.note}</Text>
            ) : null}
          </Stack>
        </Section>

        {request.productName ? (
          <Section title="Attached medicine">
            <Text className="text-[13.5px] font-bold text-ink">
              {request.productName} · {request.qty}
            </Text>
          </Section>
        ) : null}

        {request.rejectionReason ? (
          <Box className="rounded-md border border-line bg-rose-bg/40 px-[18px] py-3.5 shadow-sm">
            <Text className="text-[12px] font-bold tracking-[0.06em] text-rose uppercase">
              Rejection reason
            </Text>
            <Text className="mt-1 text-[13.5px] text-ink">{request.rejectionReason}</Text>
          </Box>
        ) : null}

        {pending ? (
          <Box className="overflow-hidden rounded-md border border-line bg-paper shadow-sm">
            <Box className="border-b border-line px-[18px] py-[15px]">
              <Heading level={3} className="text-[15px]">
                Fulfillment
              </Heading>
              <Text className="mt-1 text-[12.5px] text-muted">
                Attach a stocked medicine to complete, or reject with a reason for the customer.
              </Text>
            </Box>
            <Box className="p-[18px]">
              <Stack className="gap-4">
                <form
                  className="grid gap-2 sm:grid-cols-[minmax(0,1fr)_auto] sm:items-end"
                  onSubmit={(event) => void findMedicines(event)}
                >
                  <Field label="Medicine" htmlFor="request-medicine">
                    <Input
                      id="request-medicine"
                      value={query}
                      onChange={(event) => setQuery(event.target.value)}
                      placeholder="Search stocked medicines"
                    />
                  </Field>
                  <Button type="submit" variant="secondary">
                    Search
                  </Button>
                </form>
                {matches.length > 0 ? (
                  <Stack className="gap-2">
                    {matches.map((medicine) => (
                      <Button
                        key={medicine.productId}
                        type="button"
                        variant="line"
                        aria-pressed={chosen?.productId === medicine.productId}
                        className="justify-start"
                        onClick={() => setChosen(medicine)}
                      >
                        {medicine.name}
                      </Button>
                    ))}
                  </Stack>
                ) : null}
                {searched && matches.length === 0 && !search.isFetching ? (
                  <Text className="text-[13.5px] text-muted">
                    No stocked medicine matches that search.
                  </Text>
                ) : null}
                {chosen ? (
                  <Text className="text-[13.5px] font-bold text-dark">
                    Attached: {chosen.name} × {request.qty}
                  </Text>
                ) : null}
                <Field label="Rejection reason" htmlFor="request-reason">
                  <Input
                    id="request-reason"
                    value={reason}
                    onChange={(event) => setReason(event.target.value)}
                    placeholder="Tell the customer why this was rejected"
                  />
                </Field>
                {error ? <Text className="text-[12.5px] font-bold text-rose">{error}</Text> : null}
              </Stack>
            </Box>
            <Stack
              direction="row"
              align="center"
              justify="end"
              className="gap-2.5 border-t border-line px-5 py-3.5"
            >
              <Button
                type="button"
                variant="rose"
                disabled={reason.trim().length === 0 || decision.isLoading}
                onClick={() => void reject()}
              >
                Reject
              </Button>
              <Button
                type="button"
                disabled={chosen === null || decision.isLoading}
                onClick={() => void complete()}
              >
                Complete
              </Button>
            </Stack>
          </Box>
        ) : null}
      </Stack>
    </Box>
  );
}
