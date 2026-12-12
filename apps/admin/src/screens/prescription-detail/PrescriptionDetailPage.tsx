import { useEffect, useState, type FormEvent, type ReactNode } from "react";
import { useAppDispatch, useAppSelector } from "@/store";
import { awaitingData } from "@/libs/types/asyncState";
import {
  decidePrescription,
  fetchPrescription,
  readPrescriptionFile,
  searchPrescriptionMedicines,
  selectPrescription,
  selectPrescriptionDecision,
  selectPrescriptionMedicines,
} from "@/store/slices/prescriptions";
import { Link, useParams } from "react-router-dom";
import { Box, Button, Field, Heading, Input, Stack, Text } from "@medmate/ui";
import { cn } from "@/libs/utils/className";
import { formatWhen, statusLabel, statusTone } from "@/libs/utils/prescriptions/model";
import { problemMessage } from "@/libs/utils/problemMessage";
import type { StockedMedicine } from "@/libs/types/prescriptions";

type Chosen = StockedMedicine & { qty: number };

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
  label,
  contentType,
}: {
  id: string;
  label: string;
  contentType: string;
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
    void dispatch(readPrescriptionFile(id))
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
  }, [dispatch, id]);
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

  return (
    <Box className="grid min-h-[320px] place-items-center overflow-hidden rounded-md border border-line bg-wash-2">
      {query.isError ? (
        <Text className="px-4 text-center text-[13px] font-bold text-rose">
          {problemMessage(query.error, "Could not open this file")}
        </Text>
      ) : query.isLoading || !src ? (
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

export function PrescriptionDetailPage() {
  const { prescriptionId = "" } = useParams();
  const id = prescriptionId;
  const dispatch = useAppDispatch();
  const detail = useAppSelector(selectPrescription);
  useEffect(() => {
    if (id.length === 0) return;
    void dispatch(fetchPrescription(id));
  }, [dispatch, id]);
  const search = useAppSelector(selectPrescriptionMedicines);
  const searchMedicines = (arg: Parameters<typeof searchPrescriptionMedicines>[0]) =>
    dispatch(searchPrescriptionMedicines(arg));
  const decision = useAppSelector(selectPrescriptionDecision);
  const decide = (arg: Parameters<typeof decidePrescription>[0]) =>
    dispatch(decidePrescription(arg));
  const [query, setQuery] = useState("");
  const [chosen, setChosen] = useState<Chosen[]>([]);
  const [reason, setReason] = useState("");
  const [error, setError] = useState<string | null>(null);
  const upload = detail.data;
  const pending = upload?.status === "pending";

  async function findMedicines(event: FormEvent) {
    event.preventDefault();
    setError(null);
    const result = await searchMedicines(query.trim());
    if ("error" in result) {
      setError(
        problemMessage(
          typeof result.payload === "string" ? result.payload : result.error,
          "Could not search medicines",
        ),
      );
    }
  }

  function addMedicine(medicine: StockedMedicine) {
    setChosen((current) =>
      current.some((line) => line.productId === medicine.productId)
        ? current
        : [...current, { ...medicine, qty: 1 }],
    );
  }

  async function approve() {
    setError(null);
    const result = await decide({
      id,
      body: {
        decision: "approve",
        lines: chosen.map((line) => ({ productId: line.productId, qty: line.qty })),
      },
    });
    if ("error" in result) {
      setError(
        problemMessage(
          typeof result.payload === "string" ? result.payload : result.error,
          "Could not approve this prescription",
        ),
      );
    }
  }

  async function reject() {
    setError(null);
    const result = await decide({ id, body: { decision: "reject", reason: reason.trim() } });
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
          {problemMessage(detail.error, "Could not load this prescription")}
        </Text>
      </Box>
    );
  }

  if (awaitingData(detail) || !upload) {
    return (
      <Box className="mx-auto max-w-[1100px]">
        <Text className="text-[13.5px] text-muted">Loading prescription</Text>
      </Box>
    );
  }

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
        <StatusPill status={upload.status} />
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
            <FilePreview id={upload.id} label={upload.fileName} contentType={upload.contentType} />
          </Stack>
        </Section>

        {upload.rejectionReason ? (
          <Box className="rounded-md border border-line bg-rose-bg/40 px-[18px] py-3.5 shadow-sm">
            <Text className="text-[12px] font-bold tracking-[0.06em] text-rose uppercase">
              Rejection reason
            </Text>
            <Text className="mt-1 text-[13.5px] text-ink">{upload.rejectionReason}</Text>
          </Box>
        ) : null}

        {upload.lines.length > 0 ? (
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
                  {upload.lines.map((line) => (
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
                Attach stocked medicines to approve, or reject with a reason for the customer.
              </Text>
            </Box>
            <Box className="p-[18px]">
              <Stack className="gap-4">
                <form
                  className="grid gap-2 sm:grid-cols-[minmax(0,1fr)_auto] sm:items-end"
                  onSubmit={findMedicines}
                >
                  <Field label="Medicine" htmlFor="medicine-query">
                    <Input
                      id="medicine-query"
                      value={query}
                      onChange={(event) => setQuery(event.target.value)}
                      placeholder="Search stocked medicines"
                    />
                  </Field>
                  <Button type="submit" variant="secondary">
                    Search
                  </Button>
                </form>
                {search.data?.medicines.length ? (
                  <Stack className="gap-2">
                    {search.data.medicines.map((medicine) => (
                      <Button
                        key={medicine.productId}
                        type="button"
                        variant="line"
                        className="justify-start"
                        onClick={() => addMedicine(medicine)}
                      >
                        {medicine.name}
                      </Button>
                    ))}
                  </Stack>
                ) : null}
                {chosen.length > 0 ? (
                  <Stack className="gap-2">
                    {chosen.map((line) => (
                      <label
                        key={line.productId}
                        className="grid grid-cols-[minmax(0,1fr)_5rem] items-center gap-3"
                      >
                        <Text className="truncate text-[13.5px] font-bold text-dark">
                          {line.name}
                        </Text>
                        <Input
                          aria-label={`Quantity for ${line.name}`}
                          inputMode="numeric"
                          value={String(line.qty)}
                          onChange={(event) => {
                            const qty = Number(event.target.value);
                            setChosen((current) =>
                              current.map((item) =>
                                item.productId === line.productId
                                  ? {
                                      ...item,
                                      qty: Number.isInteger(qty) && qty > 0 ? qty : item.qty,
                                    }
                                  : item,
                              ),
                            );
                          }}
                        />
                      </label>
                    ))}
                  </Stack>
                ) : null}
                <Field label="Rejection reason" htmlFor="rejection-reason">
                  <Input
                    id="rejection-reason"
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
                disabled={reason.trim().length === 0 || decision.status === "loading"}
                onClick={() => void reject()}
              >
                Reject
              </Button>
              <Button
                type="button"
                disabled={chosen.length === 0 || decision.status === "loading"}
                onClick={() => void approve()}
              >
                Approve
              </Button>
            </Stack>
          </Box>
        ) : null}
      </Stack>
    </Box>
  );
}
