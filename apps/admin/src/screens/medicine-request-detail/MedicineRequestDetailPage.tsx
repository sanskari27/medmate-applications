import { useEffect, useState, type ReactNode } from "react";
import { useAppDispatch, useAppSelector } from "@/store";
import { awaitingData } from "@/libs/types/asyncState";
import {
  decideMedicineRequest,
  fetchMedicineRequests,
  selectMedicineRequest,
  selectMedicineRequests,
  selectRequestDecision,
} from "@/store/slices/medicineRequests";
import { Link, useParams } from "react-router-dom";
import { Box, Button, Field, Heading, Input, Stack, Text } from "@medmate/ui";
import { cn } from "@/libs/utils/className";
import {
  formatWhen,
  prescriptionNeedLabel,
  statusLabel,
  statusTone,
  timingLabel,
} from "@/libs/utils/medicineRequests/model";
import { problemMessage } from "@/libs/utils/problemMessage";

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
  const dispatch = useAppDispatch();
  const list = useAppSelector(selectMedicineRequests);
  const reviewed = useAppSelector(selectMedicineRequest);
  const decision = useAppSelector(selectRequestDecision);
  const [productId, setProductId] = useState("");
  const [expiresOn, setExpiresOn] = useState("");
  const [reason, setReason] = useState("");
  const [error, setError] = useState<string | null>(null);
  useEffect(() => {
    if (requestId.length === 0) return;
    void dispatch(fetchMedicineRequests("all"));
  }, [dispatch, requestId]);

  const row = list.data?.requests.find((item) => item.id === requestId);
  const result = reviewed.data?.id === requestId ? reviewed.data : null;
  const canComplete =
    productId.trim().length > 0 && expiresOn.length > 0 && decision.status !== "loading";
  const decide = (arg: Parameters<typeof decideMedicineRequest>[0]) =>
    dispatch(decideMedicineRequest(arg));

  async function complete() {
    setError(null);
    const outcome = await decide({
      id: requestId,
      body: { decision: "complete", productId: productId.trim(), expiresOn },
    });
    if ("error" in outcome) {
      setError(problemMessage(outcome.payload, "Could not complete this request"));
    }
  }

  async function reject() {
    setError(null);
    const outcome = await decide({
      id: requestId,
      body: { decision: "reject", reason: reason.trim() },
    });
    if ("error" in outcome) {
      setError(problemMessage(outcome.payload, "Could not reject this request"));
    }
  }

  if (requestId.length === 0 || (awaitingData(list) && !row)) {
    return (
      <Box className="mx-auto max-w-[1100px]">
        <Text className="text-[13.5px] text-muted">Loading request</Text>
      </Box>
    );
  }

  if (list.status === "failed") {
    return (
      <Box className="mx-auto max-w-[1100px]">
        <Text className="text-[12.5px] font-bold text-rose">
          {problemMessage(list.error, "Could not load this request")}
        </Text>
      </Box>
    );
  }

  if (!row) {
    return (
      <Box className="mx-auto max-w-[1100px]">
        <Text className="text-[13.5px] text-ink">This request is not in the list.</Text>
      </Box>
    );
  }

  const status = result?.status ?? row.status;
  const pending = status === "pending";

  return (
    <Box className="mx-auto max-w-[1100px]">
      <Box className="mb-4">
        <Button variant="ghost" asChild>
          <Link to="/medicine-requests">← Medicine requests</Link>
        </Button>
      </Box>
      <Box className="mb-1.5 flex flex-wrap items-baseline gap-2.5">
        <Text className="font-display text-[20px] font-extrabold text-dark">
          {row.name} × {row.qty}
        </Text>
        <StatusPill status={status} />
      </Box>
      <Text className="mb-5 text-[13px] text-muted">
        {row.customerPhone} · {prescriptionNeedLabel(row.prescription)} · {timingLabel(row.timing)}{" "}
        · {formatWhen(row.createdAt)}
        {row.neededAt ? ` · ${formatWhen(row.neededAt)}` : ""}
      </Text>
      <Stack className="gap-4">
        {result?.productName ? (
          <Section title="Attached medicine">
            <Text className="text-[13.5px] font-bold text-ink">
              {result.productName} · {row.qty}
            </Text>
          </Section>
        ) : null}
        {result?.rejectionReason ? (
          <Box className="rounded-md border border-line bg-rose-bg/40 px-[18px] py-3.5 shadow-sm">
            <Text className="text-[12px] font-bold tracking-[0.06em] text-rose uppercase">
              Rejection reason
            </Text>
            <Text className="mt-1 text-[13.5px] text-ink">{result.rejectionReason}</Text>
          </Box>
        ) : null}
        {pending ? (
          <Box className="overflow-hidden rounded-md border border-line bg-paper shadow-sm">
            <Box className="border-b border-line px-[18px] py-[15px]">
              <Heading level={3} className="text-[15px]">
                Review
              </Heading>
              <Text className="mt-1 text-[12.5px] text-muted">
                Enter a stocked product id to complete this request, or reject it. The server does
                not provide a medicine list.
              </Text>
            </Box>
            <Box className="grid gap-4 p-[18px]">
              <Field label="Product id" htmlFor="request-product">
                <Input
                  id="request-product"
                  value={productId}
                  onChange={(event) => setProductId(event.target.value)}
                />
              </Field>
              <Field label="Expiry" htmlFor="request-expiry">
                <Input
                  id="request-expiry"
                  type="date"
                  value={expiresOn}
                  onChange={(event) => setExpiresOn(event.target.value)}
                />
              </Field>
              <Field label="Rejection reason" htmlFor="rejection-reason">
                <Input
                  id="rejection-reason"
                  value={reason}
                  onChange={(event) => setReason(event.target.value)}
                />
              </Field>
              {error ? <Text className="text-[12.5px] font-bold text-rose">{error}</Text> : null}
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
                disabled={reason.trim().length === 0 || decision.status === "loading"}
                onClick={() => void reject()}
              >
                Reject
              </Button>
              <Button type="button" disabled={!canComplete} onClick={() => void complete()}>
                Complete
              </Button>
            </Stack>
          </Box>
        ) : null}
      </Stack>
    </Box>
  );
}
