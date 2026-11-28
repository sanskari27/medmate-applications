import { useEffect, useState, type FormEvent } from "react";
import { Link, useParams } from "react-router-dom";
import { Box } from "@/components/ui/Box";
import { Button } from "@/components/ui/Button";
import { Field } from "@/components/ui/Field";
import { Input } from "@/components/ui/Input";
import { Stack } from "@/components/ui/Stack";
import { Text } from "@/components/ui/Text";
import { formatWhen, statusLabel } from "../../model";
import { problemMessage } from "../../problemMessage";
import {
  useDecidePrescriptionMutation,
  useLazySearchMedicinesQuery,
  usePrescriptionDetailQuery,
  useReadPrescriptionFileQuery,
} from "../../services/prescriptions.api";
import type { StockedMedicine } from "../../types";

type Chosen = StockedMedicine & { qty: number };

function FilePreview({
  id,
  label,
  contentType,
}: {
  id: string;
  label: string;
  contentType: string;
}) {
  const query = useReadPrescriptionFileQuery(id);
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

export function PrescriptionDetailPage() {
  const { prescriptionId = "" } = useParams();
  const id = prescriptionId;
  const detail = usePrescriptionDetailQuery(id, { skip: id.length === 0 });
  const [searchMedicines, search] = useLazySearchMedicinesQuery();
  const [decide, decision] = useDecidePrescriptionMutation();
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
      setError(problemMessage(result.error, "Could not search medicines"));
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
      setError(problemMessage(result.error, "Could not approve this prescription"));
    }
  }

  async function reject() {
    setError(null);
    const result = await decide({ id, body: { decision: "reject", reason: reason.trim() } });
    if ("error" in result) {
      setError(problemMessage(result.error, "Could not reject this prescription"));
    }
  }

  if (detail.isError) {
    return (
      <Text className="text-[13.5px] font-bold text-rose">
        {problemMessage(detail.error, "Could not load this prescription")}
      </Text>
    );
  }
  if (detail.isLoading || !upload) {
    return <Text className="text-[13.5px] text-muted">Loading prescription</Text>;
  }

  return (
    <Stack className="gap-4">
      <Link to="/prescriptions" className="text-[13px] font-bold text-mid">
        Back to prescriptions
      </Link>
      <Stack className="gap-1">
        <Text className="text-[15px] font-bold text-dark">{upload.customerPhone}</Text>
        <Text variant="muted">
          {statusLabel(upload.status)} · {formatWhen(upload.createdAt)}
        </Text>
      </Stack>
      <FilePreview id={upload.id} label={upload.fileName} contentType={upload.contentType} />
      {upload.rejectionReason ? (
        <Text className="text-[13.5px] text-ink-2">Reason: {upload.rejectionReason}</Text>
      ) : null}
      {upload.lines.length > 0 ? (
        <Stack className="gap-2">
          {upload.lines.map((line) => (
            <Text key={line.productId} className="text-[13.5px] text-ink">
              {line.name} · {line.qty}
            </Text>
          ))}
        </Stack>
      ) : null}
      {pending ? (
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
                  <Text className="truncate text-[13.5px] font-bold text-dark">{line.name}</Text>
                  <Input
                    aria-label={`Quantity for ${line.name}`}
                    inputMode="numeric"
                    value={String(line.qty)}
                    onChange={(event) => {
                      const qty = Number(event.target.value);
                      setChosen((current) =>
                        current.map((item) =>
                          item.productId === line.productId
                            ? { ...item, qty: Number.isInteger(qty) && qty > 0 ? qty : item.qty }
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
          {error ? <Text className="text-[13.5px] font-bold text-rose">{error}</Text> : null}
          <Stack direction="row" className="flex-wrap gap-2">
            <Button
              type="button"
              disabled={chosen.length === 0 || decision.isLoading}
              onClick={() => void approve()}
            >
              Approve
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
