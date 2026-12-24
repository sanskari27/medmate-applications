import { useEffect, useId, useRef, useState } from "react";
import { Field, Input, Select } from "@medmate/ui";
import { cn } from "@/libs/utils/className";
import { addDays } from "@/libs/utils/dateUtils";

const SEARCH_DELAY = 400;

/**
 * Searches when the typing stops, or at once with Enter. Enter on an unchanged text loads the list
 * again and stays on its page: the `ListTable` around it does that.
 */
export function SearchField({
  label,
  hint,
  value,
  check,
  onSearch,
}: {
  /** Says what it searches, for example "Search orders". */
  label: string;
  /** What can be typed. */
  hint: string;
  value: string;
  /** Why this text cannot be searched yet. It is shown only after Enter, not while typing. */
  check?: (text: string) => string | null;
  onSearch: (value: string) => void;
}) {
  const id = useId();
  const [text, setText] = useState(value);
  const [problem, setProblem] = useState<string | null>(null);
  const sent = useRef(value);
  const search = useRef(onSearch);
  search.current = onSearch;
  const checker = useRef(check);
  checker.current = check;

  function problemOf(next: string) {
    return (next && checker.current?.(next)) || null;
  }

  function send(next: string) {
    sent.current = next;
    search.current(next);
  }

  useEffect(() => {
    // Only a change from outside, such as Back or "Clear filters", replaces the typed text.
    if (value === sent.current) return;
    sent.current = value;
    setText(value);
  }, [value]);

  useEffect(() => {
    const timer = window.setTimeout(() => {
      const next = text.trim();
      if (next !== sent.current && !problemOf(next)) send(next);
    }, SEARCH_DELAY);
    return () => window.clearTimeout(timer);
  }, [text]);

  return (
    <div role="search" className="min-w-[260px] flex-1">
      <form
        onSubmit={(event) => {
          event.preventDefault();
          const next = text.trim();
          const wrong = problemOf(next);
          setProblem(wrong);
          if (!wrong && next === sent.current) return;
          event.stopPropagation();
          if (!wrong) send(next);
        }}
        // "Clear filters" of a `ListTable` drops text that was not searched yet.
        onReset={() => {
          setText("");
          setProblem(null);
        }}
      >
        <Field label={label} htmlFor={id} gap="tight" error={problem ?? undefined}>
          <Input
            id={id}
            type="search"
            aria-invalid={problem !== null}
            value={text}
            placeholder={hint}
            autoComplete="off"
            spellCheck={false}
            className="h-9 py-0"
            onChange={(event) => {
              setText(event.target.value);
              setProblem(null);
            }}
          />
        </Field>
      </form>
    </div>
  );
}

export function FilterSelect<Value extends string>({
  label,
  value,
  options,
  onChange,
}: {
  label: string;
  value: Value;
  options: readonly (readonly [value: Value, label: string])[];
  onChange: (value: Value) => void;
}) {
  const id = useId();
  return (
    <Field label={label} htmlFor={id} gap="tight" className="min-w-[132px]">
      <Select
        id={id}
        className="h-9"
        value={value}
        onChange={(event) => onChange(event.target.value as Value)}
      >
        {options.map(([option, name]) => (
          <option key={option} value={option}>
            {name}
          </option>
        ))}
      </Select>
    </Field>
  );
}

/** The main split of a list, by status. A second press on a pressed tab does not clear it. */
export function FilterTabs<Value extends string>({
  label,
  value,
  options,
  onChange,
}: {
  label: string;
  value: Value;
  options: readonly { value: Value; label: string; count?: number }[];
  onChange: (value: Value) => void;
}) {
  return (
    <div role="group" aria-label={label} className="flex flex-wrap px-2">
      {options.map((option) => {
        const pressed = option.value === value;
        return (
          <button
            key={option.value}
            type="button"
            aria-pressed={pressed}
            onClick={() => onChange(option.value)}
            className={cn(
              "-mb-px cursor-pointer border-b-2 px-3 py-2.5 text-[13px] whitespace-nowrap focus-visible:rounded-xs focus-visible:shadow-focus focus-visible:outline-none focus-visible:ring-inset",
              pressed
                ? "border-mid font-bold text-dark"
                : "border-transparent font-medium text-muted hover:text-ink",
            )}
          >
            {option.label}
            {option.count === undefined ? null : (
              <>
                {" "}
                <span className="tabular-nums text-muted">{option.count}</span>
              </>
            )}
          </button>
        );
      })}
    </div>
  );
}

/** A year that is still being typed, such as 0002, is not a day yet. */
const COMPLETE = "2000";

export function FilterDay({
  label,
  value,
  required,
  onChange,
}: {
  label: string;
  value: string;
  required: boolean;
  onChange: (day: string) => void;
}) {
  const id = useId();
  const [text, setText] = useState(value);
  useEffect(() => setText(value), [value]);

  function type(next: string) {
    setText(next);
    if (next === "" ? !required : next >= COMPLETE) onChange(next);
  }

  return (
    <Field label={label} htmlFor={id} gap="tight">
      <Input
        id={id}
        type="date"
        className="h-9 w-auto py-0"
        value={text}
        required={required}
        onChange={(event) => type(event.target.value)}
        onBlur={() => setText(value)}
      />
    </Field>
  );
}

/**
 * The first and the last day of a list. With `limit` both days are needed, and the other day moves
 * along when the period gets longer than this many days or turns around.
 */
export function FilterDays({
  from,
  to,
  limit,
  onChange,
}: {
  from: string;
  to: string;
  limit?: number;
  /** Without a limit, an empty text means that the person cleared the day. */
  onChange: (days: { from?: string; to?: string }) => void;
}) {
  function first(day: string) {
    if (!limit) return onChange({ from: day });
    const last = addDays(day, limit - 1);
    onChange({ from: day, to: to < day ? day : to > last ? last : to });
  }

  function last(day: string) {
    if (!limit) return onChange({ to: day });
    const start = addDays(day, 1 - limit);
    onChange({ from: from > day ? day : from < start ? start : from, to: day });
  }

  return (
    <>
      <FilterDay label="From" value={from} required={!!limit} onChange={first} />
      <FilterDay label="To" value={to} required={!!limit} onChange={last} />
    </>
  );
}
