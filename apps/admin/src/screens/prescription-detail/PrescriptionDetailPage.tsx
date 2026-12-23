import { useEffect, useState, type ReactNode } from "react";
import { useAppDispatch, useAppSelector } from "@/store";
import { awaitingData } from "@/libs/types/asyncState";
import {
  decidePrescription,
  fetchPrescriptions,
  readPrescriptionFile,
  selectPrescription,
  selectPrescriptionDecision,
  selectPrescriptions,
} from "@/store/slices/prescriptions";
import { Link, useParams } from "react-router-dom";
import { Box, Button, Field, Heading, Input, Stack, Text } from "@medmate/ui";
import { cn } from "@/libs/utils/className";
import { formatWhen, statusLabel, statusTone } from "@/libs/utils/prescriptions/model";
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
  contentType: string;
}) {
  const dispatch = useAppDispatch();
  const [src, setSrc] = useState<string | null>(null);
  const [failed, setFailed] = useState<string | null>(null);
  useEffect(() => {
    let cancelled = false;
    let objectUrl = "";
    setSrc(null);
    setFailed(null);
    void dispatch(readPrescriptionFile({ id, page }))
      .unwrap()
      .then((blob: Blob) => {
        if (cancelled) return;
        objectUrl = URL.createObjectURL(blob);
        setSrc(objectUrl);
      })
      .catch((error: unknown) => {
        if (cancelled) return;
        setFailed(problemMessage(error, "Could not open this file"));
      });
    return () => {
      cancelled = true;
      if (objectUrl) URL.revokeObjectURL(objectUrl);
    };
  }, [dispatch, id, page]);

  return (
    <Box className="grid min-h-[320px] place-items-center overflow-hidden rounded-md border border-line bg-wash-2">
      {failed ? (
        <Text className="px-4 text-center text-[13px] font-bold text-rose">{failed}</Text>
      ) : !src ? (
        <Text className="text-[13px] text-muted">Opening file</Text>
      ) : contentType.startsWith("image/") ? (
        <img src={src} alt={label} className="max-h-[520px] w-full object-contain" />
      ) : contentType === "application/pdf" ? (
        <iframe title={label} src={src} className="h-[520px] w-full bg-paper" />
      ) : (
        <Text className="px-4 text-center text-[13px] text-muted">
          This file cannot be previewed.
        </Text>
      )}
    </Box>
  );
}

function wholeQty(value: string): number | null {
  if (!/^\d+$/.test(value)) return null;
  const qty = Number(value);
  if (qty < 1 || qty > 99) return null;
  return qty;
}

export function PrescriptionDetailPage() {
  const { prescriptionId = "" } = useParams();
  const id = prescriptionId;
  const dispatch = useAppDispatch();
  const list = useAppSelector(selectPrescriptions);
  const reviewed = useAppSelector(selectPrescription);
  const decision = useAppSelector(selectPrescriptionDecision);
  const [medicines, setMedicines] = useState([{ productId: "", quantity: "1" }]);
  const [doctor, setDoctor] = useState("");
  const [expiresOn, setExpiresOn] = useState("");
  const [reason, setReason] = useState("");
  const [error, setError] = useState<string | null>(null);
  useEffect(() => {
    if (id.length === 0) return;
    void dispatch(fetchPrescriptions("all"));
  }, [dispatch, id]);

  const upload = list.data?.uploads.find((row) => row.id === id);
  const result = reviewed.data?.id === id ? reviewed.data : null;
  const canApprove =
    medicines.every((row) => row.productId.trim().length > 0 && wholeQty(row.quantity) != null) &&
    doctor.trim().length > 0 &&
    expiresOn.length > 0 &&
    decision.status !== "loading";
  const decide = (arg: Parameters<typeof decidePrescription>[0]) =>
    dispatch(decidePrescription(arg));

  function changeMedicine(index: number, change: { productId?: string; quantity?: string }) {
    setMedicines((rows) => rows.map((row, at) => (at === index ? { ...row, ...change } : row)));
  }

  async function approve() {
    setError(null);
    const outcome = await decide({
      id,
      body: {
        decision: "approve",
        expiresOn,
        prescribedBy: doctor.trim(),
        lines: medicines.map((row) => ({
          productId: row.productId.trim(),
          qty: Number(row.quantity),
        })),
      },
    });
    if ("error" in outcome) {
      setError(problemMessage(outcome.payload, "Could not approve this prescription"));
    }
  }

  async function reject() {
    setError(null);
    const outcome = await decide({ id, body: { decision: "reject", reason: reason.trim() } });
    if ("error" in outcome) {
      setError(problemMessage(outcome.payload, "Could not reject this prescription"));
    }
  }

  if (id.length === 0 || (awaitingData(list) && !upload)) {
    return (
      <Box className="mx-auto max-w-[1100px]">
        <Text className="text-[13.5px] text-muted">Loading prescription</Text>
      </Box>
    );
  }

  if (list.status === "failed") {
    return (
      <Box className="mx-auto max-w-[1100px]">
        <Text className="text-[12.5px] font-bold text-rose">
          {problemMessage(list.error, "Could not load this prescription")}
        </Text>
      </Box>
    );
  }

  if (!upload) {
    return (
      <Box className="mx-auto max-w-[1100px]">
        <Text className="text-[13.5px] text-ink">This prescription is not in the upload list.</Text>
      </Box>
    );
  }

  const status = result?.status ?? upload.status;
  const pending = status === "pending";

  return (
    <Box className="mx-auto max-w-[1100px]">
      <Box className="mb-4">
        <Button variant="ghost" asChild>
          <Link to="/prescriptions">← Prescriptions</Link>
        </Button>
      </Box>
      <Box className="mb-1.5 flex flex-wrap items-baseline gap-2.5">
        <Text className="font-display text-[20px] font-extrabold text-dark">
          {upload.customerPhone}
        </Text>
        <StatusPill status={status} />
      </Box>
      <Text className="mb-5 text-[13px] text-muted">{formatWhen(upload.createdAt)}</Text>
      <Stack className="gap-4">
        <Section title="Prescription">
          <Stack className="gap-3">
            <Text
              as="span"
              className="inline-flex w-fit max-w-full items-center truncate rounded-xs border border-line-2 bg-paper px-[7px] py-0.5 font-mono text-[10.5px] font-bold text-ink-2"
              title={upload.fileName}
            >
              {upload.fileName}
            </Text>
            {(upload.pages && upload.pages.length > 0
              ? upload.pages
              : [{ index: 0, fileName: upload.fileName, contentType: upload.contentType }]
            ).map((page) => (
              <FilePreview
                key={page.index}
                id={upload.id}
                page={page.index}
                label={page.fileName}
                contentType={page.contentType}
              />
            ))}
          </Stack>
        </Section>
        {result?.rejectionReason ? (
          <Box className="rounded-md border border-line bg-rose-bg/40 px-[18px] py-3.5 shadow-sm">
            <Text className="text-[12px] font-bold tracking-[0.06em] text-rose uppercase">
              Rejection reason
            </Text>
            <Text className="mt-1 text-[13.5px] text-ink">{result.rejectionReason}</Text>
          </Box>
        ) : null}
        {result && result.lines.length > 0 ? (
          <Section title="Approved medicines">
            <Box className="overflow-x-auto">
              <table className="w-full border-separate border-spacing-0 text-[13.5px]">
                <thead>
                  <tr>
                    {["Medicine", "Qty"].map((heading) => (
                      <th
                        key={heading}
                        className={cn(
                          "bg-wash-2 px-3.5 py-[11px] text-[10.5px] font-bold tracking-[0.07em] whitespace-nowrap text-muted uppercase",
                          heading === "Medicine" ? "text-left" : "text-right",
                        )}
                      >
                        {heading}
                      </th>
                    ))}
                  </tr>
                </thead>
                <tbody>
                  {result.lines.map((line) => (
                    <tr key={line.productId}>
                      <td className="border-t border-line px-3.5 py-[11px] font-bold text-ink">
                        {line.name}
                      </td>
                      <td className="border-t border-line px-3.5 py-[11px] text-right tabular-nums text-ink-2">
                        {line.qty}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </Box>
          </Section>
        ) : null}
        {pending ? (
          <Box className="overflow-hidden rounded-md border border-line bg-paper shadow-sm">
            <Box className="border-b border-line px-[18px] py-[15px]">
              <Heading level={3} className="text-[15px]">
                Review
              </Heading>
              <Text className="mt-1 text-[12.5px] text-muted">
                Enter every medicine on the prescription to approve, or reject with a reason. The
                customer can order only the medicines you list. The server does not provide a
                medicine list.
              </Text>
            </Box>
            <Box className="grid gap-4 p-[18px]">
              {medicines.map((row, index) => {
                const suffix = index === 0 ? "" : ` ${index + 1}`;
                return (
                  <Stack key={index} className="gap-4">
                    <Field label={`Product id${suffix}`} htmlFor={`medicine-product-${index}`}>
                      <Input
                        id={`medicine-product-${index}`}
                        value={row.productId}
                        onChange={(event) =>
                          changeMedicine(index, { productId: event.target.value })
                        }
                      />
                    </Field>
                    <Field label={`Quantity${suffix}`} htmlFor={`medicine-qty-${index}`}>
                      <Input
                        id={`medicine-qty-${index}`}
                        inputMode="numeric"
                        value={row.quantity}
                        onChange={(event) =>
                          changeMedicine(index, { quantity: event.target.value })
                        }
                      />
                    </Field>
                    {index > 0 ? (
                      <Button
                        type="button"
                        variant="ghost"
                        size="sm"
                        className="w-fit"
                        onClick={() => setMedicines((rows) => rows.filter((_, at) => at !== index))}
                      >
                        Remove medicine {index + 1}
                      </Button>
                    ) : null}
                  </Stack>
                );
              })}
              <Button
                type="button"
                variant="line"
                size="sm"
                className="w-fit"
                onClick={() => setMedicines((rows) => [...rows, { productId: "", quantity: "1" }])}
              >
                Add another medicine
              </Button>
              <Field label="Doctor on the prescription" htmlFor="medicine-doctor">
                <Input
                  id="medicine-doctor"
                  value={doctor}
                  maxLength={120}
                  onChange={(event) => setDoctor(event.target.value)}
                />
              </Field>
              <Field label="Expiry" htmlFor="medicine-expiry">
                <Input
                  id="medicine-expiry"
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
                  placeholder="Tell the customer why this was rejected"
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
              <Button type="button" disabled={!canApprove} onClick={() => void approve()}>
                Approve
              </Button>
            </Stack>
          </Box>
        ) : null}
      </Stack>
    </Box>
  );
}
