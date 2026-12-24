import { useId, type ReactNode } from "react";
import { Heading } from "@medmate/ui";
import type { FieldSection } from "@/libs/types/fieldSection";
import { cn } from "@/libs/utils/className";
import { maskText } from "@/libs/utils/maskText";
import { MaskedValue } from "../MaskedValue";

/** One surface with a title. Never put a section, a border box or a card inside it. */
export function Section({
  title,
  action,
  flush = false,
  children,
}: {
  title: string;
  /** Belongs to this part only, such as "Add FAQ" or a count. */
  action?: ReactNode;
  /** For a table, which brings its own padding. */
  flush?: boolean;
  children: ReactNode;
}) {
  const id = useId();
  return (
    <section
      aria-labelledby={id}
      className="min-w-0 overflow-hidden rounded-md border border-line bg-paper"
    >
      <div className="flex min-h-11 items-center justify-between gap-3 border-b border-line px-4 py-2">
        <Heading level={2} id={id} className="text-sm font-bold tracking-normal">
          {title}
        </Heading>
        {action}
      </div>
      <div className={flush ? undefined : "p-4"}>{children}</div>
    </section>
  );
}

const grids = {
  1: "",
  2: "sm:grid-cols-2",
  3: "sm:grid-cols-2 xl:grid-cols-3",
  4: "sm:grid-cols-2 xl:grid-cols-4",
} as const;

export type Fact = [label: string, value: ReactNode];

/** Labels with their values. An empty value shows a dash. */
export function FactList({ items, columns = 1 }: { items: Fact[]; columns?: keyof typeof grids }) {
  return (
    <dl className={cn("grid gap-x-6 gap-y-3", grids[columns])}>
      {items.map(([label, value]) => (
        <div key={label} className="min-w-0">
          <dt className="text-xs text-muted">{label}</dt>
          <dd className="m-0 mt-0.5 text-[13.5px] font-medium break-words whitespace-pre-wrap text-ink">
            {value === null || value === undefined || value === "" ? "—" : value}
          </dd>
        </div>
      ))}
    </dl>
  );
}

/** Sections of plain fields, as the models of a pharmacy and an application give them. */
export function FieldSections({
  sections,
  reveal,
}: {
  sections: FieldSection[];
  /** Fetches one masked field in full. */
  reveal: (field: string, reason: string) => Promise<string>;
}) {
  return sections.map(({ title, rows }) => (
    <Section key={title} title={title}>
      <FactList
        columns={3}
        items={rows.map(({ label, value, dateTime, masked }): Fact => {
          if (masked) {
            return [
              label,
              <MaskedValue
                name={label}
                masked={maskText(value)}
                right={masked.right}
                reveal={(reason) => reveal(masked.field, reason)}
              />,
            ];
          }
          return [label, dateTime ? <time dateTime={dateTime}>{value}</time> : value];
        })}
      />
    </Section>
  ));
}
