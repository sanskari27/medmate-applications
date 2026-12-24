import { useEffect, useState, type ReactNode } from "react";
import { Link, useLocation, useNavigate } from "react-router-dom";
import { Heading, Text } from "@medmate/ui";
import { IconChevronLeft } from "@/components/atoms/Icon";
import { Notice } from "@/components/molecules/Notice";

type PageState = { from?: string; notice?: string } | null;

/** The frame of every page: one title, at most one primary action, then the content. */
export function Page({
  title,
  sub,
  back,
  status,
  actions,
  notice,
  error,
  waiting = false,
  children,
}: {
  title: string;
  /** One line under the title: what the page is for, or the ids and times of a record. */
  sub?: ReactNode;
  /** The list that this record belongs to. It keeps the filters that the person came with. */
  back?: { to: string; label: string };
  /** The one state of the record. */
  status?: ReactNode;
  actions?: ReactNode;
  /** The result of the last action. A page can also get one from the page before it. */
  notice?: string | null;
  /** Why the last action failed, when no dialog is open to show it. */
  error?: string | null;
  /** The record is not here yet. The arrival notice stays for the page that follows. */
  waiting?: boolean;
  children: ReactNode;
}) {
  const { pathname, search, state } = useLocation();
  const navigate = useNavigate();
  const given = state as PageState;
  const [arrived] = useState(given?.notice ?? null);
  const from = back && given?.from?.split("?")[0] === back.to ? given.from : back?.to;

  useEffect(() => {
    document.title = `${title} · MedMate admin`;
  }, [title]);

  const spent = !waiting && given?.notice !== undefined;
  useEffect(() => {
    // A reload or Back must not show the old result again.
    if (spent) navigate(pathname + search, { replace: true, state: { from: given?.from } });
  }, [spent, navigate, pathname, search, given?.from]);

  const result = notice ?? (error ? null : arrived);
  return (
    <div className="mx-auto grid max-w-[1440px] grid-cols-[minmax(0,1fr)] gap-4">
      <header className="grid gap-1">
        {back && from ? (
          <Link
            to={from}
            className="-ml-1 inline-flex w-fit items-center gap-0.5 rounded-xs text-[13px] font-medium text-muted hover:text-ink hover:underline"
          >
            <IconChevronLeft size={16} />
            {back.label}
          </Link>
        ) : null}
        <div className="flex flex-wrap items-start justify-between gap-x-4 gap-y-3">
          <div className="min-w-0">
            <div className="flex flex-wrap items-center gap-x-3 gap-y-1">
              <Heading level={1} className="text-[22px] font-bold break-words">
                {title}
              </Heading>
              {status}
            </div>
            {sub ? (
              <Text className="mt-1 max-w-[90ch] text-[13.5px] text-muted" asChild>
                <div>{sub}</div>
              </Text>
            ) : null}
          </div>
          {actions ? <div className="flex flex-wrap items-center gap-2">{actions}</div> : null}
        </div>
      </header>
      {/* Always there, because a screen reader can miss a region that arrives with its text. */}
      <div role="status" className="empty:absolute">
        {result ? <Notice tone="good">{result}</Notice> : null}
      </div>
      {error ? <Notice tone="bad">{error}</Notice> : null}
      {children}
    </div>
  );
}
