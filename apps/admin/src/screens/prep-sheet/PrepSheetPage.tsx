import { useEffect, useRef, useState } from "react";
import { useParams } from "react-router-dom";
import { Button, Field, Input } from "@medmate/ui";
import { LeaveGuard } from "@/components/molecules/LeaveGuard";
import { EmptyState } from "@/components/molecules/EmptyState";
import { Loaded } from "@/components/molecules/PageStates";
import { Section } from "@/components/molecules/Section";
import { StatusPill } from "@/components/molecules/StatusPill";
import { Page } from "@/components/organisms";
import { useFresh } from "@/libs/hooks/useFresh";
import { useLoad } from "@/libs/hooks/useLoad";
import { argKey } from "@/libs/types/asyncState";
import { displayDateTime } from "@/libs/utils/dateUtils";
import { downloadCsv } from "@/libs/utils/downloadCsv";
import { fileName, type CatalogHit, type LineBody, type PrepDetail } from "@/libs/utils/prep/model";
import { problemMessage } from "@/libs/utils/problemMessage";
import { useAppDispatch, useAppSelector } from "@/store";
import {
  exportPrep,
  fetchPrep,
  renamePrep,
  savePrepLines,
  selectPrep,
  selectPrepExport,
  selectPrepLines,
} from "@/store/slices/prep";
import { LinesTable } from "./components/LinesTable";
import { ProductSearch } from "./components/ProductSearch";
import {
  bodyOf,
  exportProblem,
  faultRow,
  focusRow,
  fromServer,
  validate,
  type DraftLine,
} from "./sheetLines";

type Baseline = { name: string; lines: LineBody[] };

export function PrepSheetPage() {
  const { listId = "" } = useParams();
  const dispatch = useAppDispatch();
  const sheet = useFresh(useAppSelector(selectPrep));
  // The store can still hold the list that was open before. Its rows must never be saved here.
  const saved = sheet.key === argKey(listId) ? sheet.data?.list : undefined;
  const saving = useAppSelector(selectPrepLines).status === "loading";
  const exporting = useAppSelector(selectPrepExport).status === "loading";
  const reload = useLoad(() => listId && dispatch(fetchPrep(listId)), listId);
  const [name, setName] = useState("");
  const [lines, setLines] = useState<DraftLine[]>([]);
  const [baseline, setBaseline] = useState<Baseline>({ name: "", lines: [] });
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [persisting, setPersisting] = useState(false);
  const taken = useRef<PrepDetail | undefined>(undefined);
  const latest = useRef({ name, lines, saved });
  latest.current = { name, lines, saved };
  const keys = useRef(0);
  const current = { name: name.trim(), lines: bodyOf(lines) };
  const dirty = JSON.stringify(current) !== JSON.stringify(baseline);

  useEffect(() => {
    const before = taken.current;
    // A rename loads the list again with the old rows, so nothing is taken until the save ends.
    if (!saved || before === saved || persisting) return;
    // A refresh of the open list waits until nothing is unsaved.
    if (dirty && before?.id === saved.id) return;
    taken.current = saved;
    const next = saved.lines.map(fromServer);
    setName(saved.name);
    setLines(next);
    setBaseline({ name: saved.name, lines: bodyOf(next) });
  }, [saved, dirty, persisting]);

  function nextKey() {
    keys.current += 1;
    return `row-${keys.current}`;
  }

  function add(hit: CatalogHit) {
    if (lines.some((line) => line.productId === hit.productId && line.batchNo.trim() === "")) {
      setError("This product and batch is already on the list");
      setNotice(null);
      return false;
    }
    setLines((rows) => [
      ...rows,
      {
        key: nextKey(),
        productId: hit.productId,
        productName: hit.productName,
        batchNo: "",
        expiry: "",
        qty: "",
        free: "",
        rate: "",
        mrp: hit.mrp == null ? "" : String(hit.mrp),
        gst: "",
      },
    ]);
    setError(null);
    setNotice(null);
    return true;
  }

  function update(key: string, field: keyof DraftLine, value: string) {
    setLines((rows) => rows.map((line) => (line.key === key ? { ...line, [field]: value } : line)));
    setError(null);
    setNotice(null);
  }

  function remove(key: string) {
    setLines((rows) => rows.filter((row) => row.key !== key));
    setNotice(null);
  }

  async function persist() {
    const problem = validate(lines);
    if (problem) {
      setError(problem);
      setNotice(null);
      focusRow(problem);
      return false;
    }
    setPersisting(true);
    try {
      let savedName = name.trim();
      if (savedName !== baseline.name) {
        const renamed = await dispatch(renamePrep({ id: listId, name: savedName })).unwrap();
        savedName = renamed.list.name;
      }
      const answer = await dispatch(savePrepLines({ id: listId, lines: bodyOf(lines) })).unwrap();
      const next = answer.list.lines.map(fromServer);
      // Older than this save, so it must not come back over it.
      taken.current = latest.current.saved;
      setBaseline({ name: savedName, lines: bodyOf(next) });
      setError(null);
      // What was typed while the save ran stays, and is not saved.
      const typed = latest.current.name !== name || latest.current.lines !== lines;
      if (!typed) {
        setName(savedName);
        setLines(next);
      }
      setNotice(typed ? null : "Saved.");
      return true;
    } catch (caught) {
      const detail = problemMessage(caught, "Could not save the list.");
      setError(detail);
      setNotice(null);
      focusRow(detail);
      return false;
    } finally {
      setPersisting(false);
    }
  }

  async function exportCsv() {
    const problem = exportProblem(lines);
    if (problem) {
      setError(problem);
      setNotice(null);
      focusRow(problem);
      return;
    }
    if (dirty) {
      const ok = await persist();
      if (!ok) return;
    }
    try {
      const csv = await dispatch(exportPrep(listId)).unwrap();
      downloadCsv(fileName(name.trim()), csv);
      setError(null);
      setNotice("Exported.");
    } catch (caught) {
      const detail = problemMessage(caught, "Could not export the list.");
      setError(detail);
      setNotice(null);
      focusRow(detail);
    }
  }

  const updated = dirty || notice ? null : updatedLabel(saved?.updatedAt);

  return (
    <Page
      title={baseline.name || "Stock list"}
      sub={updated}
      back={{ to: "/inventory-prep", label: "Lists" }}
      status={dirty ? <StatusPill tone="warn" label="Unsaved" /> : null}
      notice={notice}
      error={error}
      actions={
        saved ? (
          <>
            <Button type="button" disabled={saving} onClick={() => void persist()}>
              {saving ? "Saving…" : "Save"}
            </Button>
            <Button
              type="button"
              variant="line"
              disabled={exporting || saving}
              onClick={() => void exportCsv()}
            >
              {exporting ? "Exporting…" : "Export CSV"}
            </Button>
          </>
        ) : null
      }
    >
      <Loaded
        state={sheet}
        arg={listId}
        loading="Loading the list."
        failed="Could not load the list."
        onRetry={reload}
      >
        {() => (
          <div className="grid grid-cols-[minmax(0,1fr)] gap-4">
            <Field label="List name" htmlFor="prep-list-name" className="max-w-md">
              <Input
                id="prep-list-name"
                value={name}
                maxLength={80}
                placeholder="List name"
                onChange={(event) => {
                  setName(event.target.value);
                  setNotice(null);
                }}
              />
            </Field>
            <ProductSearch onAdd={add} />
            <Section
              title="Lines"
              flush
              action={
                <span className="text-[12.5px] tabular-nums text-muted">
                  {lines.length} {lines.length === 1 ? "row" : "rows"}
                </span>
              }
            >
              {lines.length === 0 ? (
                <EmptyState
                  title="No lines yet"
                  body="Search the catalog above. Each product becomes a row you can fill in before export."
                />
              ) : (
                <LinesTable
                  lines={lines}
                  fault={faultRow(error)}
                  onChange={update}
                  onRemove={remove}
                />
              )}
            </Section>
          </div>
        )}
      </Loaded>
      <LeaveGuard
        dirty={dirty}
        title="Save this list?"
        body="You have unsaved changes."
        busy={saving}
        onSave={persist}
      />
    </Page>
  );
}

function updatedLabel(value: string | undefined) {
  if (!value) return null;
  const formatted = displayDateTime(value);
  return formatted === "—" ? null : `Updated ${formatted}`;
}
