import { useEffect, useState } from "react";
import { AmountInput, Box, Button, Field, Heading, Input, Modal, Stack, Text } from "@medmate/ui";
import { useDebounced } from "@/libs/hooks/useDebounced";
import { asyncView } from "@/libs/types/asyncState";
import {
  ADJUST_REASONS,
  canSellLoose,
  type AdjustReason,
  type InventoryProduct,
} from "@/libs/utils/inventoryUtils/model";
import { problemMessage } from "@/libs/utils/problemMessage";
import { blankLine } from "@/libs/utils/purchasesUtils/model";
import { useAppDispatch, useAppSelector } from "@/store/hooks";
import { findInventory, saveAdjustment, selectInventoryAdjust } from "@/store/slices/inventory";
import { searchMedicinesRequest } from "@/store/slices/purchases";
import { adjustPayload, adjustProblem, type AdjustLine } from "./adjustment";

type Hit = Pick<InventoryProduct, "productId" | "name" | "marketer" | "pack"> & {
  mrp?: string;
  loose?: boolean;
  batches?: InventoryProduct["batches"];
};

const selectClass =
  "w-full rounded-sm border border-line-2 bg-paper px-3 py-[9px] text-sm text-ink outline-none focus:border-mid focus:shadow-focus";

export function AdjustStockDialog({ onClose }: { onClose: () => void }) {
  const dispatch = useAppDispatch();
  const save = asyncView(useAppSelector(selectInventoryAdjust));
  const [reason, setReason] = useState<AdjustReason>("opening");
  const [note, setNote] = useState("");
  const [lines, setLines] = useState<AdjustLine[]>([]);
  const [search, setSearch] = useState("");
  const [hits, setHits] = useState<Hit[] | null>(null);
  const [failure, setFailure] = useState<string | null>(null);
  const settled = useDebounced(search.trim());
  // Empty while the person types, so an answer for older text is dropped.
  const needle = settled === search.trim() ? settled : "";
  const opening = reason === "opening";
  const problem = adjustProblem(reason, lines);

  useEffect(() => {
    if (needle.length < 2) return;
    let current = true;
    const found: Promise<Hit[]> = opening
      ? dispatch(searchMedicinesRequest(needle))
          .unwrap()
          .then((result) => result.medicines)
      : dispatch(findInventory({ q: needle, size: 10 }))
          .unwrap()
          .then((result) =>
            result.products.map((product) => ({ ...product, loose: canSellLoose(product) })),
          );
    found.then(
      (rows) => {
        if (!current) return;
        setFailure(null);
        setHits(rows);
      },
      (error: unknown) => {
        if (current) setFailure(problemMessage(error, "Could not search medicines"));
      },
    );
    return () => {
      current = false;
    };
  }, [dispatch, needle, opening]);

  function add(hit: Hit) {
    const line = {
      ...blankLine(),
      productId: hit.productId,
      name: hit.name,
      mrp: hit.mrp ?? "",
      looseQty: "",
      loose: hit.loose === true,
      batches: hit.batches ?? [],
    };
    setLines((current) => [...current, line]);
    setSearch("");
    setHits(null);
  }

  function update(lineKey: string, patch: Partial<AdjustLine>) {
    setLines((current) =>
      current.map((line) => (line.key === lineKey ? { ...line, ...patch } : line)),
    );
  }

  function pickBatch(line: AdjustLine, batchNo: string) {
    const batch = line.batches.find((row) => row.batchNo === batchNo);
    update(line.key, {
      batchNo,
      expiry: batch?.expiry ?? "",
      rate: batch?.rate ?? "",
      mrp: batch?.mrp ?? "",
      gst: String(batch?.gst ?? ""),
    });
  }

  async function submit() {
    setFailure(null);
    const result = await dispatch(saveAdjustment(adjustPayload(reason, note, lines)));
    if (saveAdjustment.fulfilled.match(result)) onClose();
    else setFailure(problemMessage(result.payload, "Could not adjust the stock"));
  }

  function text(line: AdjustLine, field: TextField, label: string, amount = false) {
    const Control = amount ? AmountInput : Input;
    return (
      <Field label={label} htmlFor={`${line.key}-${field}`}>
        <Control
          id={`${line.key}-${field}`}
          inputMode={amount ? "decimal" : field === "batchNo" ? "text" : "numeric"}
          type={field === "expiry" ? "month" : "text"}
          maxLength={field === "batchNo" ? 40 : undefined}
          value={line[field]}
          onChange={(event) => update(line.key, { [field]: event.target.value })}
        />
      </Field>
    );
  }

  return (
    <Modal label="Adjust stock" onClose={onClose} panelClassName="w-full max-w-[860px]">
      <Stack gap={3} className="max-h-[calc(100vh-4rem)] overflow-auto p-5">
        <Heading level={3}>Adjust stock</Heading>
        <Box className="grid gap-3 md:grid-cols-2">
          <Field label="Why the stock changes" htmlFor="adjust-reason">
            <select
              id="adjust-reason"
              className={selectClass}
              value={reason}
              onChange={(event) => {
                setReason(event.target.value as AdjustReason);
                // Opening stock lines have no batch list, and the other lines have no new batch.
                setLines([]);
                setHits(null);
                setSearch("");
              }}
            >
              {ADJUST_REASONS.map((row) => (
                <option key={row.id} value={row.id}>
                  {row.label}
                </option>
              ))}
            </select>
          </Field>
          <Field label="Note" htmlFor="adjust-note">
            <Input
              id="adjust-note"
              maxLength={240}
              value={note}
              onChange={(event) => setNote(event.target.value)}
            />
          </Field>
        </Box>
        <Field label="Add a medicine" htmlFor="adjust-search">
          <Input
            id="adjust-search"
            value={search}
            placeholder="Search medicine"
            onChange={(event) => {
              setSearch(event.target.value);
              setHits(null);
            }}
          />
        </Field>
        {hits ? (
          <Stack gap={1} className="rounded-md border border-line p-2">
            {hits.length === 0 ? (
              <Text className="text-13 text-muted">No medicines match your search.</Text>
            ) : null}
            {hits.map((hit) => (
              <Button
                key={hit.productId}
                type="button"
                variant="ghost"
                size="sm"
                className="justify-start"
                onClick={() => add(hit)}
              >
                {[hit.name, hit.pack, hit.marketer].filter(Boolean).join(" · ")}
              </Button>
            ))}
          </Stack>
        ) : null}
        {lines.map((line) => {
          const batch = line.batches.find((row) => row.batchNo === line.batchNo);
          return (
            <Box
              key={line.key}
              role="group"
              aria-label={line.name}
              className="rounded-md border border-line p-3"
            >
              <Stack direction="row" align="center" justify="between" gap={2} className="mb-2">
                <Text className="font-bold">{line.name}</Text>
                <Button
                  type="button"
                  variant="ghost"
                  size="sm"
                  aria-label={`Remove ${line.name}`}
                  onClick={() =>
                    setLines((current) => current.filter((row) => row.key !== line.key))
                  }
                >
                  Remove
                </Button>
              </Stack>
              <Box className="grid grid-cols-2 gap-3 md:grid-cols-4">
                {opening ? (
                  text(line, "batchNo", "Batch")
                ) : (
                  <Field label="Batch" htmlFor={`${line.key}-batch`}>
                    <select
                      id={`${line.key}-batch`}
                      className={selectClass}
                      value={line.batchNo}
                      onChange={(event) => pickBatch(line, event.target.value)}
                    >
                      <option value="">Select</option>
                      {line.batches.map((row) => (
                        <option key={row.batchNo} value={row.batchNo}>
                          {row.batchNo} · {row.expiry}
                        </option>
                      ))}
                    </select>
                  </Field>
                )}
                {opening || reason === "correction" ? text(line, "expiry", "Expiry") : null}
                {reason === "correction"
                  ? null
                  : text(line, "qty", reason === "count" ? "Counted" : "Quantity")}
                {reason === "count" && line.loose ? text(line, "looseQty", "Counted loose") : null}
                {opening ? text(line, "freeQty", "Free") : null}
                {opening || reason === "correction" ? (
                  <>
                    {text(line, "rate", "Rate ₹", true)}
                    {text(line, "mrp", "MRP ₹", true)}
                    <Field label="GST %" htmlFor={`${line.key}-gst`}>
                      <select
                        id={`${line.key}-gst`}
                        className={selectClass}
                        value={line.gst}
                        onChange={(event) => update(line.key, { gst: event.target.value })}
                      >
                        <option value="">Select</option>
                        {["0", "5", "12", "18"].map((rate) => (
                          <option key={rate}>{rate}</option>
                        ))}
                      </select>
                    </Field>
                  </>
                ) : null}
              </Box>
              {batch && reason !== "correction" ? (
                <Text className="mt-2 text-13 text-muted">
                  Stock now: {batch.qty}
                  {batch.looseQty ? ` + ${batch.looseQty} loose` : ""}
                </Text>
              ) : null}
            </Box>
          );
        })}
        {lines.length > 0 && problem ? <Text className="text-13 text-muted">{problem}</Text> : null}
        {failure ? (
          <Text className="text-13 font-bold text-rose" role="alert">
            {failure}
          </Text>
        ) : null}
        <Stack direction="row" justify="end" gap={2}>
          <Button type="button" variant="secondary" onClick={onClose}>
            Cancel
          </Button>
          <Button
            type="button"
            disabled={save.isLoading || problem != null || lines.length > 200}
            onClick={() => void submit()}
          >
            Save stock
          </Button>
        </Stack>
      </Stack>
    </Modal>
  );
}

type TextField = "batchNo" | "expiry" | "qty" | "freeQty" | "looseQty" | "rate" | "mrp";
