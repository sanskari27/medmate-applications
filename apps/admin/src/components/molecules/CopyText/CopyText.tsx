import type { ReactNode } from "react";
import { Button } from "@medmate/ui";
import { useAction } from "@/libs/hooks/useAction";

/** A long id. It can be selected, or copied with the button. */
export function CopyText({
  name,
  text,
  children,
}: {
  /** Completes "Copy …", for example "record id". */
  name: string;
  text: string;
  /** Stands in place of the full text, such as a link with a short id. */
  children?: ReactNode;
}) {
  const copy = useAction();
  return (
    <span className="inline-flex flex-wrap items-baseline gap-x-2">
      {children && !copy.error ? (
        <span>{children}</span>
      ) : (
        <span className="break-all">{text}</span>
      )}
      <Button
        type="button"
        variant="link"
        size="sm"
        aria-label={`Copy ${name}`}
        onClick={() => void copy.run(() => navigator.clipboard.writeText(text), "Copied")}
      >
        Copy
      </Button>
      <span role="status" className="text-[12.5px] text-muted">
        {copy.error ? "Select the text to copy it." : copy.notice}
      </span>
    </span>
  );
}
