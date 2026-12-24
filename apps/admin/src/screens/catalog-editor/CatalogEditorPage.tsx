import { useEffect, useId, useMemo, useRef, useState, type FormEvent } from "react";
import { useParams } from "react-router-dom";
import { Button, Text } from "@medmate/ui";
import { ErrorState, Loaded } from "@/components/molecules/PageStates";
import { Section } from "@/components/molecules/Section";
import { Page } from "@/components/organisms";
import { useAsked } from "@/libs/hooks/useAsked";
import { useFresh } from "@/libs/hooks/useFresh";
import { useLoad } from "@/libs/hooks/useLoad";
import { argKey } from "@/libs/types/asyncState";
import {
  childLists,
  draftFrom,
  emptyDraft,
  parentFields,
  productBody,
  type CatalogKind,
  type CatalogProduct,
  type ChildList,
  type Draft,
  type ParentField,
} from "@/libs/utils/catalog/model";
import { problemMessage } from "@/libs/utils/problemMessage";
import { useAppDispatch, useAppSelector } from "@/store";
import {
  fetchProduct,
  saveProduct,
  selectCatalogProduct,
  selectCatalogSave,
} from "@/store/slices/catalog";
import { ChildEditor } from "./components/ChildEditor";
import { DetailsDialog } from "./components/DetailsDialog/DetailsDialog";
import { ParentControl, ProductSection } from "./components/ProductFields";
import { RowDialog } from "./components/RowDialog/RowDialog";
import { entryName } from "./entryName";

const identityKeys = new Set([
  "productId",
  "displayName",
  "productName",
  "marketerName",
  "marketingCompany",
  "medicineType",
  "type",
  "productForm",
  "package",
  "packagingType",
  "qtyAmount",
  "qtyUnit",
  "mrp",
]);

function blankRow(list: Extract<ChildList, { shape: "object" }>): Record<string, string> {
  const row: Record<string, string> = {};
  for (const column of list.columns) row[column.key] = "";
  return row;
}

type RowTarget = { key: string; index: number | null };

/** A row goes into the form only, so nothing runs while its dialog is open. */
const NO_ACTION = { busy: false, error: null, clear: () => {} };

export function CatalogEditorPage({ kind }: { kind: CatalogKind }) {
  const { productId } = useParams();
  const creating = productId === undefined;
  const formName = useId();
  const formId = useId();
  const dispatch = useAppDispatch();
  const detail = useFresh(useAppSelector(selectCatalogProduct));
  const id = productId ?? "";
  const reload = useLoad(() => creating || dispatch(fetchProduct(id)), id);
  const pending = useAppSelector(selectCatalogSave);
  const save = (arg: Parameters<typeof saveProduct>[0]) => dispatch(saveProduct(arg));
  const [edited, setEdited] = useState<Draft | null>(null);
  const [failure, setFailure] = useState<string | null>(null);
  const [saved, setSaved] = useState(false);
  const changes = useRef(0);
  const [detailsOpen, setDetailsOpen] = useState(false);
  const blank = useMemo(() => emptyDraft(kind), [kind]);
  // The store can still hold the product that was open before.
  const loaded = detail.data && detail.key === argKey(id) ? productFor(kind, detail.data) : null;
  const draft = edited ?? (creating ? blank : loaded ? draftFrom(kind, loaded) : null);
  // The dialog holds the place of a row, and a refresh can put another row there.
  const {
    asked: rowTarget,
    ask: openRow,
    close: closeRow,
    problem: rowProblem,
  } = useAsked<RowTarget>(NO_ACTION, ({ key, index }) =>
    index === null ? null : [draft?.texts[key]?.[index], draft?.objects[key]?.[index]],
  );
  const taken = useRef(detail.data);
  useEffect(() => {
    if (taken.current === detail.data) return;
    taken.current = detail.data;
    // Nothing is unsaved, so a refresh shows what a colleague changed.
    if (saved) setEdited(null);
  }, [detail.data, saved]);
  const title = creating
    ? kind === "drug"
      ? "New drug"
      : "New FMCG"
    : draft?.fields.productName || id;

  async function onSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const current = draft!;
    setSaved(false);
    const parsed = productBody(kind, current);
    if (!parsed.body) {
      setFailure(parsed.error ?? "Product is not valid");
      const idReady = (current.fields.productId ?? "").trim().length > 0;
      const nameReady = (current.fields.productName ?? "").trim().length > 0;
      if (idReady && nameReady) setDetailsOpen(true);
      return;
    }
    setFailure(null);
    const sent = changes.current;
    try {
      await save({
        kind,
        productId: creating ? undefined : productId,
        body: parsed.body,
      }).unwrap();
      // What was typed while the save ran is not saved.
      setSaved(changes.current === sent);
    } catch (error) {
      setFailure(problemMessage(error, "Could not save this product"));
    }
  }

  function update(next: Draft) {
    changes.current += 1;
    setEdited(next);
    setSaved(false);
  }

  const activeList = rowTarget ? childLists(kind).find((list) => list.key === rowTarget.key) : null;
  const fields = parentFields(kind);
  const identity = fields.filter((field) => identityKeys.has(field.key));
  const details = fields.filter((field) => !identityKeys.has(field.key));
  const filledDetails = details.filter((field) => (draft?.fields[field.key] ?? "").trim() !== "");

  function control(form: Draft, field: ParentField) {
    return (
      <ParentControl
        key={field.key}
        field={field}
        formName={formName}
        readOnly={field.key === "productId" && !creating}
        value={form.fields[field.key] ?? ""}
        invalid={
          failure === "Product is not valid" &&
          field.required === true &&
          !(form.fields[field.key] ?? "").trim()
        }
        onChange={(value) => update({ ...form, fields: { ...form.fields, [field.key]: value } })}
      />
    );
  }

  function saveRow(values: Record<string, string>) {
    const form = draft!;
    const list = activeList!;
    const target = rowTarget!;
    if (list.shape === "text") {
      const rows = [...(form.texts[list.key] ?? [])];
      const value = values.value ?? "";
      if (target.index === null) rows.push(value);
      else rows[target.index] = value;
      update({ ...form, texts: { ...form.texts, [list.key]: rows } });
    } else {
      const rows = [...(form.objects[list.key] ?? [])];
      if (target.index === null) rows.push(values);
      else rows[target.index] = values;
      update({ ...form, objects: { ...form.objects, [list.key]: rows } });
    }
    closeRow();
  }

  function editor(form: Draft) {
    return (
      <form id={formId} aria-label={title} className="grid gap-4" onSubmit={onSubmit}>
        <div className="grid items-start gap-4 xl:grid-cols-[minmax(0,1.6fr)_minmax(260px,0.7fr)]">
          <ProductSection kind={kind} formName={formName} draft={form} onChange={update}>
            {identity.map((field) => control(form, field))}
          </ProductSection>
          <Section
            title="Product details"
            action={
              <Button type="button" size="sm" variant="line" onClick={() => setDetailsOpen(true)}>
                Edit details
              </Button>
            }
          >
            <div className="grid gap-2">
              <Text variant="muted">Storage, origin, and the longer descriptions.</Text>
              <Text className="text-[13.5px] font-bold text-dark">
                {filledDetails.length === 0
                  ? "Nothing filled yet"
                  : `${filledDetails.length} of ${details.length} filled`}
              </Text>
              {filledDetails.length > 0 ? (
                <ul className="flex flex-wrap gap-1.5">
                  {filledDetails.slice(0, 4).map((field) => (
                    <li
                      key={field.key}
                      className="rounded-full bg-wash px-2 py-0.5 text-[12.5px] font-semibold text-dark"
                    >
                      {field.label}
                    </li>
                  ))}
                </ul>
              ) : null}
            </div>
          </Section>
        </div>
        <div className="grid items-start gap-4 lg:grid-cols-2 xl:grid-cols-3">
          {childLists(kind).map((list) => (
            <div
              key={list.key}
              className={list.key === "categories" ? "lg:col-span-2 xl:col-span-3" : "min-w-0"}
            >
              <ChildEditor
                list={list}
                draft={form}
                onChange={update}
                onEdit={(index) => openRow({ key: list.key, index })}
              />
            </div>
          ))}
        </div>
      </form>
    );
  }

  if (creating && !draft) return null;

  return (
    <Page
      title={title}
      sub={<span>{kind === "drug" ? "Drug" : "FMCG"}</span>}
      back={{ to: "/catalog", label: "Catalogue" }}
      notice={saved ? "Saved." : null}
      error={failure ?? rowProblem}
      actions={
        draft ? (
          <Button type="submit" form={formId} disabled={pending.status === "loading"}>
            {creating ? "Create product" : "Save product"}
          </Button>
        ) : null
      }
    >
      {creating ? (
        editor(draft!)
      ) : (
        <Loaded
          state={detail}
          arg={id}
          loading="Loading product"
          failed="Product was not found"
          onRetry={reload}
        >
          {() =>
            draft ? editor(draft) : <ErrorState message="Product was not found" onRetry={reload} />
          }
        </Loaded>
      )}
      {detailsOpen ? (
        <DetailsDialog onClose={() => setDetailsOpen(false)}>
          {details.map((field) => control(draft!, field))}
        </DetailsDialog>
      ) : null}
      {activeList && rowTarget ? (
        <RowDialog
          title={`${rowTarget.index === null ? "Add" : "Edit"} ${entryName(activeList.label)}`}
          list={activeList}
          mode={rowTarget.index === null ? "add" : "edit"}
          initial={initialValues(activeList, draft!, rowTarget.index)}
          onClose={closeRow}
          onSave={saveRow}
        />
      ) : null}
    </Page>
  );
}

function initialValues(
  list: ChildList,
  draft: Draft,
  index: number | null,
): Record<string, string> {
  if (list.shape === "text") {
    const current = index === null ? "" : (draft.texts[list.key]?.[index] ?? "");
    return { value: current };
  }
  if (index === null) return blankRow(list);
  return { ...blankRow(list), ...(draft.objects[list.key]?.[index] ?? {}) };
}

function productFor(
  kind: CatalogKind,
  data: { drug: CatalogProduct[]; fmcg: CatalogProduct[] },
): CatalogProduct | null {
  const rows = kind === "drug" ? data.drug : data.fmcg;
  return rows[0] ?? null;
}
