import { useState } from "react";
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
  useMedicineRequestDetailQuery,
} from "../../services/requests.api";

export function MedicineRequestDetailPage() {
  const { requestId = "" } = useParams();
  const detail = useMedicineRequestDetailQuery(requestId, { skip: requestId.length === 0 });
  const [decide, decision] = useDecideMedicineRequestMutation();
  const [reason, setReason] = useState("");
  const [error, setError] = useState<string | null>(null);
  const request = detail.data;
  const pending = request?.status === "pending";

  async function complete() {
    setError(null);
    const result = await decide({ id: requestId, body: { decision: "complete" } });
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
      {request.rejectionReason ? (
        <Text className="text-[13.5px] text-ink-2">Reason: {request.rejectionReason}</Text>
      ) : null}
      {pending ? (
        <Stack className="gap-4">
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
            <Button type="button" disabled={decision.isLoading} onClick={() => void complete()}>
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
