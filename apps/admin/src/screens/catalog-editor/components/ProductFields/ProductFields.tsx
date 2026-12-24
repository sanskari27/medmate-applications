import type { ReactNode } from "react";
import { Field, Input, Select, Stack, Switch, Text } from "@medmate/ui";
import { Section } from "@/components/molecules/Section";
import { cn } from "@/libs/utils/className";
import type { CatalogKind, Draft, ParentField } from "@/libs/utils/catalog/model";

const areaClass =
  "w-full rounded-sm border border-line-2 bg-paper px-3 py-[9px] text-[13.5px] text-ink outline-none hover:border-[#b9d0c2] focus:border-mid focus:shadow-focus";

/** The name, pack and price fields, with the two choices of how the product is sold. */
export function ProductSection({
  kind,
  formName,
  draft,
  onChange,
  children,
}: {
  kind: CatalogKind;
  formName: string;
  draft: Draft;
  onChange: (draft: Draft) => void;
  children: ReactNode;
}) {
  return (
    <Section title="Product">
      <div className="grid gap-4">
        <div className="grid gap-3 sm:grid-cols-2">{children}</div>
        <div className="grid gap-4 border-t border-line pt-4 sm:grid-cols-2">
          {kind === "drug" ? (
            <fieldset className="grid gap-2">
              <legend className="text-[13px] font-bold text-dark">Prescription required</legend>
              <div className="inline-flex w-fit rounded-sm border border-line-2 bg-canvas p-0.5">
                <PrescriptionChoice
                  formName={formName}
                  checked={draft.prescriptionRequired}
                  label="Yes"
                  onChange={() => onChange({ ...draft, prescriptionRequired: true })}
                />
                <PrescriptionChoice
                  formName={formName}
                  checked={!draft.prescriptionRequired}
                  label="No"
                  onChange={() => onChange({ ...draft, prescriptionRequired: false })}
                />
              </div>
            </fieldset>
          ) : null}
          <Stack direction="row" align="center" className="gap-3">
            <Switch
              checked={draft.looselySellable}
              label="Sell loose"
              onClick={() => onChange({ ...draft, looselySellable: !draft.looselySellable })}
            />
            <Text className="text-[13px] font-bold text-dark">Sell loose</Text>
          </Stack>
        </div>
      </div>
    </Section>
  );
}

export function ParentControl({
  field,
  formName,
  value,
  readOnly,
  invalid,
  onChange,
}: {
  field: ParentField;
  formName: string;
  value: string;
  readOnly: boolean;
  invalid: boolean;
  onChange: (value: string) => void;
}) {
  const id = `${formName}-${field.key}`;
  const label = field.required ? `${field.label} *` : field.label;
  return (
    <Field label={label} htmlFor={id} className={field.multiline ? "sm:col-span-2" : undefined}>
      {field.multiline ? (
        <textarea
          id={id}
          name={field.key}
          className={areaClass}
          rows={3}
          value={value}
          required={field.required}
          aria-invalid={invalid || undefined}
          onChange={(event) => onChange(event.target.value)}
        />
      ) : field.options ? (
        <Select
          id={id}
          name={field.key}
          value={value}
          aria-invalid={invalid || undefined}
          onChange={(event) => onChange(event.target.value)}
        >
          <option value="">Select</option>
          {field.options.map((option) => (
            <option key={option} value={option}>
              {option}
            </option>
          ))}
          {value && !field.options.includes(value) ? <option value={value}>{value}</option> : null}
        </Select>
      ) : (
        <Input
          id={id}
          name={field.key}
          value={value}
          required={field.required}
          readOnly={readOnly}
          aria-invalid={invalid || undefined}
          inputMode={field.numeric ? "decimal" : undefined}
          autoCorrect={field.key === "productId" ? "off" : undefined}
          autoCapitalize={field.key === "productId" ? "none" : undefined}
          spellCheck={field.key === "productId" ? false : undefined}
          className={readOnly ? "bg-canvas text-muted" : undefined}
          onChange={(event) => onChange(event.target.value)}
        />
      )}
    </Field>
  );
}

function PrescriptionChoice({
  formName,
  checked,
  label,
  onChange,
}: {
  formName: string;
  checked: boolean;
  label: string;
  onChange: () => void;
}) {
  return (
    <label
      className={cn(
        "cursor-pointer rounded-xs px-3 py-1.5 text-[13px] font-bold",
        checked ? "bg-mid text-white" : "text-ink-2",
      )}
    >
      <input
        className="sr-only"
        type="radio"
        name={`${formName}-prescription`}
        checked={checked}
        onChange={onChange}
      />
      {label}
    </label>
  );
}
