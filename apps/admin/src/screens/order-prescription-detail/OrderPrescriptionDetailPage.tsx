import { useEffect, useState, type ReactNode } from "react";
import { useAppDispatch, useAppSelector } from "@/store";
import { awaitingData } from "@/libs/types/asyncState";
import {
  decideOrderPrescription,
  fetchOrderPrescription,
  readOrderPrescriptionFile,
  selectOrderPrescription,
  selectOrderPrescriptionDecision,
} from "@/store/slices/orderPrescriptions";
import { Link, useParams } from "react-router-dom";
import { Box, Button, Field, Heading, Input, Stack, Text } from "@medmate/ui";
import { cn } from "@/libs/utils/className";
import {
  deliveryLabel,
  formatWhen,
  money,
  paymentLabel,
  statusLabel,
  statusTone,
} from "@/libs/utils/orderPrescriptions/model";
import { prescriptionPages } from "@/libs/utils/orders/model";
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

function FilePreview({
  id,
  page,
  label,
  contentType,
}: {
  id: string;
  page: number;
  label: string;
  contentType: string | null;
}) {
  const dispatch = useAppDispatch();
  const [blob, setBlob] = useState<Blob | null>(null);
  const [blobError, setBlobError] = useState<string | null>(null);
  const [blobLoading, setBlobLoading] = useState(false);
  useEffect(() => {
    let cancelled = false;
    setBlob(null);
    setBlobLoading(true);
    setBlobError(null);
    void dispatch(readOrderPrescriptionFile({ id, page }))
      .unwrap()
      .then((next: Blob) => {
        if (!cancelled) setBlob(next);
      })
      .catch((error: unknown) => {
        if (!cancelled)
          setBlobError(typeof error === "string" ? error : "Could not open this file");
      })
      .finally(() => {
        if (!cancelled) setBlobLoading(false);
      });
    return () => {
      cancelled = true;
    };
  }, [dispatch, id, page]);
  const query = {
    data: blob,
    currentData: blob,
    error: blobError,
    isError: blobError != null,
    isLoading: blobLoading,
    isFetching: blobLoading,
  };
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

  const kind = contentType ?? query.data?.type ?? "";

  return (
    <Box className="grid min-h-[320px] place-items-center overflow-hidden rounded-md border border-line bg-wash-2">
      {query.isError ? (
        <Text className="px-4 text-center text-[13px] font-bold text-rose">
          {problemMessage(query.error, "Could not open this file")}
        </Text>
      ) : query.isLoading || !src ? (
        <Text className="text-[13px] text-muted">Opening file</Text>
      ) : kind.startsWith("image/") ? (
        <img src={src} alt={label} className="max-h-[520px] w-full object-contain" />
      ) : kind === "application/pdf" ? (
        <iframe title={label} src={src} className="h-[520px] w-full bg-paper" />
      ) : (
        <Text className="px-4 text-center text-[13px] text-muted">
          This file cannot be previewed.
        </Text>
      )}
    </Box>
  );
}

function PrescriptionPages({
  id,
  fileName,
  contentType,
  count,
}: {
  id: string;
  fileName: string;
  contentType: string;
  count: number | undefined;
}) {
  const pages = prescriptionPages(count);
  return pages.map((page) => (
    <div key={page} className="grid gap-1.5">
      {pages.length > 1 ? (
        <Text variant="muted">
          Page {page + 1} of {pages.length}
        </Text>
      ) : null}
      <FilePreview
        id={id}
        page={page}
        label={pages.length > 1 ? `${fileName}, page ${page + 1}` : fileName}
        // The order names only the first page's type.
        contentType={page === 0 ? contentType : null}
      />
    </div>
  ));
}

export function OrderPrescriptionDetailPage() {
  const { orderId = "" } = useParams();
  const dispatch = useAppDispatch();
  const detail = useAppSelector(selectOrderPrescription);
  useEffect(() => {
    if (orderId.length === 0) return;
    void dispatch(fetchOrderPrescription(orderId));
  }, [dispatch, orderId]);
  const decision = useAppSelector(selectOrderPrescriptionDecision);
  const decide = (arg: Parameters<typeof decideOrderPrescription>[0]) =>
    dispatch(decideOrderPrescription(arg));
  const [reason, setReason] = useState("");
  const [doctor, setDoctor] = useState("");
  const [error, setError] = useState<string | null>(null);
  const order = detail.data;
  const pending = order?.status === "PRESCRIPTION_PENDING";

  async function approve() {
    setError(null);
    const result = await decide({
      id: orderId,
      body: { decision: "approve", prescribedBy: doctor.trim() },
    });
    if ("error" in result) {
      setError(
        problemMessage(
          typeof result.payload === "string" ? result.payload : result.error,
          "Could not verify this prescription",
        ),
      );
    }
  }

  async function reject() {
    setError(null);
    const result = await decide({
      id: orderId,
      body: { decision: "reject", reason: reason.trim() },
    });
    if ("error" in result) {
      setError(
        problemMessage(
          typeof result.payload === "string" ? result.payload : result.error,
          "Could not reject this prescription",
        ),
      );
    }
  }

  if (detail.status === "failed") {
    return (
      <Box className="mx-auto max-w-[1100px]">
        <Text className="text-[12.5px] font-bold text-rose">
          {problemMessage(detail.error, "Could not load this order prescription")}
        </Text>
      </Box>
    );
  }

  if (awaitingData(detail) || !order) {
    return (
      <Box className="mx-auto max-w-[1100px]">
        <Text className="text-[13.5px] text-muted">Loading order prescription</Text>
      </Box>
    );
  }

  const phone = order.customer?.phone ?? order.address?.receiverPhone ?? "Unknown";
  const name = order.customer?.displayName ?? order.address?.receiverName ?? null;
  const rxLines = order.lines.filter((line) => line.requiresPrescription).length;

  return (
    <Box className="mx-auto max-w-[1100px]">
      <Box className="mb-4">
        <Button variant="ghost" asChild>
          <Link to="/order-prescriptions">← Order prescriptions</Link>
        </Button>
      </Box>

      <Box className="mb-1.5 flex flex-wrap items-baseline gap-2.5">
        <Text className="font-display text-[20px] font-extrabold text-dark">{phone}</Text>
        <StatusPill status={order.status} />
      </Box>
      <Text className="mb-5 text-[13px] text-muted">
        {name ? `${name} · ` : ""}
        {deliveryLabel(order.deliveryType)} · {paymentLabel(order.paymentMethod)} ·{" "}
        {formatWhen(order.createdAt)}
        {rxLines > 0 ? ` · ${rxLines} Rx item${rxLines === 1 ? "" : "s"}` : ""}
      </Text>

      <Stack className="gap-4">
        <Section title="Prescription">
          {order.prescriptionContentType && order.prescriptionFileName ? (
            <Stack className="gap-3">
              <Text
                as="span"
                className="inline-flex w-fit max-w-full items-center truncate rounded-xs border border-line-2 bg-paper px-[7px] py-0.5 font-mono text-[10.5px] font-bold text-ink-2"
                title={order.prescriptionFileName}
              >
                {order.prescriptionFileName}
              </Text>
              <PrescriptionPages
                id={order.id}
                fileName={order.prescriptionFileName}
                contentType={order.prescriptionContentType}
                count={order.prescriptionPages}
              />
            </Stack>
          ) : (
            <Text className="text-[13.5px] text-muted">No prescription file on this order.</Text>
          )}
        </Section>

        {order.address ? (
          <Section title="Delivery">
            <Stack className="gap-1.5">
              <Text className="text-[13.5px] font-bold text-ink">
                {order.address.receiverName}
                <Text as="span" className="ml-2 font-normal text-muted">
                  {order.address.receiverPhone}
                </Text>
              </Text>
              <Text className="text-[13.5px] text-ink-2">
                {order.address.line1}
                {order.address.line2 ? `, ${order.address.line2}` : ""}
              </Text>
              <Text className="text-[13px] text-muted">
                {[order.address.landmark, order.address.city, order.address.pincode]
                  .filter(Boolean)
                  .join(" · ")}
              </Text>
              {order.address.label ? (
                <Text
                  as="span"
                  className="mt-1 inline-flex w-fit items-center rounded-full bg-gray-pill px-[9px] py-[3px] text-[11px] font-bold text-muted"
                >
                  {order.address.label}
                </Text>
              ) : null}
              {order.deliveryInstructions ? (
                <Text className="mt-2 rounded-sm border border-line bg-wash-2 px-3 py-2.5 text-[13px] text-ink-2">
                  {order.deliveryInstructions}
                </Text>
              ) : null}
            </Stack>
          </Section>
        ) : null}

        <Section title="Items">
          <Box className="overflow-x-auto">
            <table className="w-full border-separate border-spacing-0 text-[13.5px]">
              <thead>
                <tr>
                  {["Product", "Qty", "Unit", "Total"].map((heading) => (
                    <th
                      key={heading}
                      className={cn(
                        "bg-wash-2 px-3.5 py-[11px] text-[10.5px] font-bold tracking-[0.07em] whitespace-nowrap text-muted uppercase",
                        heading === "Product" ? "text-left" : "text-right",
                      )}
                    >
                      {heading}
                    </th>
                  ))}
                </tr>
              </thead>
              <tbody>
                {order.lines.map((line) => (
                  <tr key={`${line.productId}-${line.pharmacyId}`}>
                    <td className="border-t border-line px-3.5 py-[11px]">
                      <Text className="font-bold text-ink">{line.name}</Text>
                      {line.requiresPrescription ? (
                        <Text
                          as="span"
                          className="mt-1 inline-flex items-center rounded-full bg-amber-bg px-[9px] py-[3px] text-[11px] font-bold text-gold-d"
                        >
                          Rx required
                        </Text>
                      ) : null}
                    </td>
                    <td className="border-t border-line px-3.5 py-[11px] text-right tabular-nums text-ink-2">
                      {line.qty}
                    </td>
                    <td className="border-t border-line px-3.5 py-[11px] text-right whitespace-nowrap tabular-nums text-ink-2">
                      {money(line.unitPrice)}
                    </td>
                    <td className="border-t border-line px-3.5 py-[11px] text-right font-bold whitespace-nowrap tabular-nums text-ink">
                      {money(line.lineTotal)}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </Box>
          <Box className="mt-4 space-y-1.5 border-t border-line pt-3.5">
            <Stack direction="row" justify="between" className="text-[13px] text-muted">
              <Text as="span">Merchandise</Text>
              <Text as="span" className="tabular-nums">
                {money(order.merchandise)}
              </Text>
            </Stack>
            <Stack direction="row" justify="between" className="text-[13px] text-muted">
              <Text as="span">Delivery</Text>
              <Text as="span" className="tabular-nums">
                {money(order.deliveryFee ?? order.delivery)}
              </Text>
            </Stack>
            {order.discount && order.discount !== "0" && order.discount !== "0.00" ? (
              <Stack direction="row" justify="between" className="text-[13px] text-muted">
                <Text as="span">Discount</Text>
                <Text as="span" className="tabular-nums">
                  −{money(order.discount)}
                </Text>
              </Stack>
            ) : null}
            <Stack
              direction="row"
              justify="between"
              className="pt-1 text-[14.5px] font-extrabold text-dark"
            >
              <Text as="span">Payable</Text>
              <Text as="span" className="tabular-nums">
                {money(order.payable)}
              </Text>
            </Stack>
          </Box>
        </Section>

        {order.statusNote ? (
          <Box className="rounded-md border border-line bg-rose-bg/40 px-[18px] py-3.5 shadow-sm">
            <Text className="text-[12px] font-bold tracking-[0.06em] text-rose uppercase">
              Status note
            </Text>
            <Text className="mt-1 text-[13.5px] text-ink">{order.statusNote}</Text>
          </Box>
        ) : null}

        {pending ? (
          <Box className="overflow-hidden rounded-md border border-line bg-paper shadow-sm">
            <Box className="border-b border-line px-[18px] py-[15px]">
              <Heading level={3} className="text-[15px]">
                Verification
              </Heading>
              <Text className="mt-1 text-[12.5px] text-muted">
                Verify the prescription against the Rx items, or reject with a reason for the
                customer.
              </Text>
            </Box>
            <Box className="grid gap-3 p-[18px]">
              <Field label="Doctor on the prescription" htmlFor="order-rx-doctor">
                <Input
                  id="order-rx-doctor"
                  value={doctor}
                  maxLength={120}
                  onChange={(event) => setDoctor(event.target.value)}
                  placeholder="Required to verify"
                />
              </Field>
              <Field label="Rejection reason" htmlFor="order-rx-reason">
                <Input
                  id="order-rx-reason"
                  value={reason}
                  onChange={(event) => setReason(event.target.value)}
                  placeholder="Required only when rejecting"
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
                onClick={() => void reject()}
                disabled={decision.status === "loading" || reason.trim().length === 0}
              >
                Reject
              </Button>
              <Button
                type="button"
                onClick={() => void approve()}
                disabled={decision.status === "loading" || doctor.trim().length === 0}
              >
                Verify prescription
              </Button>
            </Stack>
          </Box>
        ) : null}
      </Stack>
    </Box>
  );
}
