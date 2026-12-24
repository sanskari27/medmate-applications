import { useEffect, useId, useState } from "react";
import { Field, Input } from "@medmate/ui";
import { appSectionsService } from "@/services/appSections";
import { problemMessage } from "@/libs/utils/problemMessage";

const searchDelayMs = 200;

export function CategoryPicker({
  value,
  taken,
  disabled,
  onChange,
}: {
  value: string;
  taken: string[];
  disabled?: boolean;
  onChange: (name: string) => void;
}) {
  const listId = useId();
  const inputId = useId();
  const [query, setQuery] = useState(value);
  const [open, setOpen] = useState(false);
  const [hits, setHits] = useState<string[]>([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const blocked = new Set(taken.filter(Boolean).map((name) => name.toLowerCase()));
  const choices = hits.filter((name) => name === value || !blocked.has(name.toLowerCase()));

  useEffect(() => {
    setQuery(value);
  }, [value]);

  useEffect(() => {
    if (!open || disabled) return;
    let cancelled = false;
    const delay = query === value ? 0 : searchDelayMs;
    const timer = window.setTimeout(() => {
      setLoading(true);
      setError(null);
      void appSectionsService
        .categories(query)
        .then((body) => {
          if (cancelled) return;
          setHits(body.categories);
        })
        .catch((cause: unknown) => {
          if (cancelled) return;
          setHits([]);
          setError(problemMessage(cause, "Could not load categories"));
        })
        .finally(() => {
          if (!cancelled) setLoading(false);
        });
    }, delay);
    return () => {
      cancelled = true;
      window.clearTimeout(timer);
    };
  }, [disabled, open, query, value]);

  function choose(name: string) {
    onChange(name);
    setQuery(name);
    setOpen(false);
  }

  return (
    <Field
      className="min-w-0 flex-1"
      label="Category"
      htmlFor={inputId}
      hint="Type to search categories already used on a drug or FMCG product"
    >
      <div className="relative">
        <Input
          id={inputId}
          role="combobox"
          aria-expanded={open}
          aria-controls={listId}
          aria-autocomplete="list"
          autoComplete="off"
          autoCorrect="off"
          autoCapitalize="none"
          spellCheck={false}
          disabled={disabled}
          placeholder="Search categories"
          value={query}
          onFocus={() => setOpen(true)}
          onChange={(event) => {
            setQuery(event.target.value);
            setOpen(true);
            if (value) onChange("");
          }}
          onBlur={() => {
            window.setTimeout(() => setOpen(false), 120);
          }}
        />
        {open ? (
          <ul
            id={listId}
            role="listbox"
            aria-label="Category matches"
            className="absolute inset-x-0 top-full z-30 mt-1 max-h-56 overflow-y-auto overscroll-contain rounded-lg border border-line bg-paper py-1 shadow-pop"
          >
            {loading ? (
              <li className="px-3 py-2 text-[13px] text-muted" role="status">
                Searching…
              </li>
            ) : null}
            {error ? (
              <li className="px-3 py-2 text-[13px] font-bold text-rose-ink" role="alert">
                {error}
              </li>
            ) : null}
            {!loading && !error && choices.length === 0 ? (
              <li className="px-3 py-2 text-[13px] text-muted">No categories match.</li>
            ) : null}
            {choices.map((name) => (
              <li key={name} role="presentation">
                <button
                  type="button"
                  role="option"
                  aria-selected={name === value}
                  className="block w-full truncate px-3 py-2 text-left text-[13px] font-bold text-ink hover:bg-wash-2"
                  onMouseDown={(event) => event.preventDefault()}
                  onClick={() => choose(name)}
                >
                  {name}
                </button>
              </li>
            ))}
          </ul>
        ) : null}
      </div>
    </Field>
  );
}
