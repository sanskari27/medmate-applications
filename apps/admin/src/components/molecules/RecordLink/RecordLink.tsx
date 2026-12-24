import type { ReactNode } from "react";
import { Link, useLocation } from "react-router-dom";
import type { Right } from "@/libs/types";
import { cn } from "@/libs/utils/className";
import { useCan } from "@/store/slices/auth";

/**
 * 04 rule 2: an id or a name is a link when the role can open the target, else plain text.
 * The target gets the address of this page, so that its back link returns to the same list.
 */
export function RecordLink({
  to,
  right,
  className,
  children,
  ...props
}: {
  to: string;
  /** Leave it out when the person can open the target for certain, such as a row of its list. */
  right?: Right;
  className?: string;
  children: ReactNode;
  title?: string;
  "aria-label"?: string;
}) {
  const can = useCan();
  const { pathname, search } = useLocation();
  if (right && !can(right)) return <span className={className}>{children}</span>;
  return (
    <Link
      to={to}
      state={{ from: pathname + search }}
      className={cn(
        "rounded-xs font-semibold text-mid underline-offset-2 hover:underline",
        className,
      )}
      {...props}
    >
      {children}
    </Link>
  );
}
