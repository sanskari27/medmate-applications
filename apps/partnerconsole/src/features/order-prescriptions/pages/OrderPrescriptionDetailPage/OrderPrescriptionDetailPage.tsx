import { useEffect, useState } from "react";
import { Link, useParams } from "react-router-dom";
import { Box } from "@/components/ui/Box";
import { Button } from "@/components/ui/Button";
import { Field } from "@/components/ui/Field";
import { Input } from "@/components/ui/Input";
import { Stack } from "@/components/ui/Stack";
import { Text } from "@/components/ui/Text";
import { useAuthState } from "@/features/authentication";
import { canReviewOrderPrescriptions, formatWhen, money, statusLabel } from "../../model";
import { problemMessage } from "../../problemMessage";
import {
  useDecidePharmacyOrderPrescriptionMutation,
  usePharmacyOrderPrescriptionDetailQuery,
  useReadPharmacyOrderPrescriptionFileQuery,
} from "../../orderPrescriptions.api";

function FilePreview({
  id,
  label,
  contentType,
}: {
  id: string;
  label: string;
  contentType: string;
}) {
  const query = useReadPharmacyOrderPrescriptionFileQuery(id);
  const [src, setSrc] = useState<string | null>(null);
  useEffect(() => {
    if (!query.data) {
      setSrc(null);
      return;
    }
    const next = URL.createObjectURL(query.data);
    setSrc(next);
    return () => URL.revokeObjectURL(next);
  }, [query.data]);

  return (
    <Box className="grid min-h-[280px] place-items-center overflow-hidden rounded-lg border border-line bg-wash-2">
      {query.isError ? (
        <Text className="px-4 text-center text-[13px] font-bold text-rose">
          {problemMessage(query.error, "Could not open this file")}
        </Text>
      ) : query.isLoading || !src ? (
        <Text className="text-[13px] text-muted">Opening file</Text>
      ) : contentType.startsWith("image/") ? (
        <img src={src} alt={label} className="max-h-[480px] w-full object-contain" />
      ) : contentType === "application/pdf" ? (
        <iframe title={label} src={src} className="h-[480px] w-full bg-paper" />
      ) : (
        <Text className="px-4 text-center text-[13px] text-muted">
          This file cannot be previewed.
        </Text>
      )}
    </Box>
  );
}

export function OrderPrescriptionDetailPage() {
  const { orderId = "" } = useParams();
  const { session } = useAuthState();
  const canReview = canReviewOrderPrescriptions(
    session?.account.pharmacyRole,
    session?.account.permissions,
  );
  const detail = usePharmacyOrderPrescriptionDetailQuery(orderId, {
    skip: orderId.length === 0,
  });
  const [decide, decision] = useDecidePharmacyOrderPrescriptionMutation();
  const [reason, setReason] = useState("");
  const [error, setError] = useState<string | null>(null);
  const order = detail.data;
  const pending = order?.status === "PHARMACIST_RX_PENDING";

  async function verify() {
    setError(null);
    const result = await decide({ id: orderId, body: { decision: "verify" } });
    if ("error" in result) {
      setError(problemMessage(result.error, "Could not verify this prescription"));
    }
  }

  async function reject() {
    setError(null);
    const result = await decide({
      id: orderId,
      body: { decision: "reject", reason: reason.trim() },
    });
    if ("error" in result) {
      setError(problemMessage(result.error, "Could not reject this prescription"));
    }
  }

  if (detail.isError) {
    return (
      <Text className="text-[13.5px] font-bold text-rose">
        {problemMessage(detail.error, "Could not load this order prescription")}
      </Text>
    );
  }
  if (detail.isLoading || !order) {
    return <Text className="text-[13.5px] text-muted">Loading order prescription</Text>;
  }

  const phone = order.customer?.phone ?? order.address?.receiverPhone ?? "Unknown";
  const name = order.customer?.displayName ?? order.address?.receiverName ?? null;

  return (
    <Stack className="gap-4">
      <Link to="/order-prescriptions" className="text-[13px] font-bold text-mid">
        Back to order prescriptions
      </Link>
      <Stack className="gap-1">
        <Text className="text-[15px] font-bold text-dark">{phone}</Text>
        {name ? <Text variant="muted">{name}</Text> : null}
        <Text variant="muted">
          {statusLabel(order.status)} · {formatWhen(order.createdAt)}
        </Text>
      </Stack>
      {order.prescriptionContentType && order.prescriptionFileName ? (
        <FilePreview
          id={order.id}
          label={order.prescriptionFileName}
          contentType={order.prescriptionContentType}
        />
      ) : (
        <Text className="text-[13.5px] text-muted">No prescription file on this order.</Text>
      )}
      {order.address ? (
        <Stack className="gap-1">
          <Text className="text-[13px] font-bold text-dark">Delivery</Text>
          <Text className="text-[13.5px] text-ink">
            {order.address.line1}
            {order.address.line2 ? `, ${order.address.line2}` : ""}
          </Text>
          <Text variant="muted">
            {order.address.city} {order.address.pincode} · {order.address.receiverPhone}
          </Text>
        </Stack>
      ) : null}
      <Stack className="gap-2">
        <Text className="text-[13px] font-bold text-dark">Items</Text>
        {order.lines.map((line) => (
          <Text key={`${line.productId}-${line.pharmacyId}`} className="text-[13.5px] text-ink">
            {line.name} · {line.qty}
            {line.requiresPrescription ? " · Rx" : ""} · {money(line.lineTotal)}
          </Text>
        ))}
        <Text className="text-[13.5px] font-bold text-dark">Payable {money(order.payable)}</Text>
      </Stack>
      {pending && canReview ? (
        <Stack className="gap-3">
          <Field label="Rejection reason" htmlFor="pharmacy-rx-reason">
            <Input
              id="pharmacy-rx-reason"
              value={reason}
              onChange={(event) => setReason(event.target.value)}
              placeholder="Required only when rejecting"
            />
          </Field>
          {error ? <Text className="text-[13.5px] font-bold text-rose">{error}</Text> : null}
          <div className="flex flex-wrap gap-2">
            <Button type="button" onClick={() => void verify()} disabled={decision.isLoading}>
              Verify prescription
            </Button>
            <Button
              type="button"
              variant="secondary"
              onClick={() => void reject()}
              disabled={decision.isLoading || reason.trim().length === 0}
            >
              Reject
            </Button>
          </div>
        </Stack>
      ) : null}
    </Stack>
  );
}
