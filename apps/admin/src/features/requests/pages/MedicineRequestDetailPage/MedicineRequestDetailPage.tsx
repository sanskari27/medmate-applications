import { useState, type FormEvent } from "react";
import { Link, useParams } from "react-router-dom";
import { Button } from "@/components/ui/Button";
import { Field } from "@/components/ui/Field";
import { Input } from "@/components/ui/Input";
import { Stack } from "@/components/ui/Stack";
import { Text } from "@/components/ui/Text";
import { formatWhen, statusLabel } from "../../model";
import { problemMessage } from "../../problemMessage";
import {
  useDecideMedicineRequestMutation,
  useLazySearchRequestMedicinesQuery,
  useMedicineRequestDetailQuery,
} from "../../services/requests.api";
import type { StockedMedicine } from "../../types";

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
      <Text className="text-[13.5px] font-bold text-rose">
        {problemMessage(detail.error, "Could not load this request")}
      </Text>
    );
  }
  if (detail.isLoading || !request) {
    return <Text className="text-[13.5px] text-muted">Loading request</Text>;
  }

  const searched = search.data !== undefined;
  const matches = search.data?.medicines ?? [];

  return (
    <Stack className="gap-4">
      <Link to="/medicine-requests" className="text-[13px] font-bold text-mid">
        Back to requests
      </Link>
      <Stack className="gap-1">
        <Text className="text-[15px] font-bold text-dark">
          {request.name} × {request.qty}
        </Text>
        <Text variant="muted">
          {statusLabel(request.status)} · {request.customerPhone} · {formatWhen(request.createdAt)}
        </Text>
      </Stack>
      <Text className="text-[13.5px] text-ink-2">{request.addressLine}</Text>
      <Text className="text-[13.5px] text-ink-2">Call {request.phone}</Text>
      {request.details ? <Text className="text-[13.5px] text-ink-2">{request.details}</Text> : null}
      {request.note ? <Text className="text-[13.5px] text-ink-2">{request.note}</Text> : null}
      {request.productName ? (
        <Text className="text-[13.5px] text-ink">
          {request.productName} · {request.qty}
        </Text>
      ) : null}
      {request.rejectionReason ? (
        <Text className="text-[13.5px] text-ink-2">Reason: {request.rejectionReason}</Text>
      ) : null}
      {pending ? (
        <Stack className="gap-4">
          <form
            className="grid gap-2 sm:grid-cols-[minmax(0,1fr)_auto] sm:items-end"
            onSubmit={(event) => void findMedicines(event)}
          >
            <Field
              label="Medicine"
              htmlFor="request-medicine"
              hint="Search medicines stocked at a pharmacy. The customer adds the one you attach."
            >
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
          {error ? <Text className="text-[13.5px] font-bold text-rose">{error}</Text> : null}
          <Stack direction="row" className="flex-wrap gap-2">
            <Button
              type="button"
              disabled={chosen === null || decision.isLoading}
              onClick={() => void complete()}
            >
              Complete
            </Button>
            <Button
              type="button"
              variant="rose"
              disabled={reason.trim().length === 0 || decision.isLoading}
              onClick={() => void reject()}
            >
              Reject
            </Button>
          </Stack>
        </Stack>
      ) : null}
    </Stack>
  );
}
