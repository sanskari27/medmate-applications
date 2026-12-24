import type { ComponentProps, ReactNode } from "react";
import { Link, useLocation, useSearchParams } from "react-router-dom";
import { cn } from "@/libs/utils/className";
import { useCan } from "@/store/slices/auth";
import { Page } from "../Page";
import { RecordHistory } from "../RecordHistory";

export type RecordTab = { id: string; label: string; content: ReactNode };

/** One record: name, state, warnings, action bar, tabs or one body, and a side area. */
export function RecordPage({
  warnings,
  actions,
  danger,
  tabs = [],
  history,
  aside,
  children,
  ...page
}: Omit<ComponentProps<typeof Page>, "actions" | "children" | "back"> & {
  back: { to: string; label: string };
  /** `Notice` elements about the record itself, such as "Paused". */
  warnings?: ReactNode;
  /** The usual next step first. */
  actions?: ReactNode;
  /** 04 rule 7: buttons that take something away stand apart from the usual next step. */
  danger?: ReactNode;
  /** The open tab is in the address. Only its content is rendered. */
  tabs?: RecordTab[];
  /** Adds a last tab with what staff changed on this record, for a role that reads the audit log. */
  history?: { type: string; id: string };
  /** Facts that help with every tab: people, money, history. */
  aside?: ReactNode;
  children?: ReactNode;
}) {
  const [params] = useSearchParams();
  const { state } = useLocation();
  const can = useCan();
  const shown =
    history && can("audit:read")
      ? [
          ...tabs,
          {
            id: "history",
            label: "History",
            content: <RecordHistory key={history.id} {...history} />,
          },
        ]
      : tabs;
  const open = shown.find((tab) => tab.id === params.get("tab")) ?? shown[0];
  const body = (
    <div className="grid min-w-0 grid-cols-[minmax(0,1fr)] content-start gap-4">
      {children}
      {open?.content}
    </div>
  );
  return (
    <Page {...page} actions={actions ? null : danger}>
      {warnings}
      {actions ? (
        <div role="group" aria-label="Actions" className="flex flex-wrap items-center gap-2">
          {actions}
          <div className="ml-auto flex flex-wrap gap-2">{danger}</div>
        </div>
      ) : null}
      {shown.length > 1 ? (
        <nav aria-label="Parts of this record" className="flex gap-1 border-b border-line-2">
          {shown.map((tab) => (
            <Link
              key={tab.id}
              to={{ search: tab === shown[0] ? "" : `?tab=${tab.id}` }}
              replace
              state={state}
              aria-current={tab === open ? "page" : undefined}
              className={cn(
                "-mb-px border-b-2 px-3 py-2 text-[13.5px]",
                tab === open
                  ? "border-mid font-bold text-dark"
                  : "border-transparent font-medium text-muted hover:text-ink",
              )}
            >
              {tab.label}
            </Link>
          ))}
        </nav>
      ) : null}
      {aside ? (
        <div className="grid grid-cols-[minmax(0,1fr)] items-start gap-4 min-[1240px]:grid-cols-[minmax(0,1fr)_360px]">
          {body}
          <aside className="grid grid-cols-[minmax(0,1fr)] gap-4">{aside}</aside>
        </div>
      ) : (
        body
      )}
    </Page>
  );
}
