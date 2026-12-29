import { useEffect, useRef, useState, type ReactNode } from "react";
import { flushSync } from "react-dom";
import { Link, Outlet, useLocation } from "react-router-dom";
import { Notice } from "@/components/molecules/Notice";
import { useAppDispatch, useAppSelector } from "@/store";
import { fetchRecoveryStatus, selectRecovery } from "@/store/slices/account";
import { useAuthState, useCan } from "@/store/slices/auth";
import { useQueueCounts } from "@/store/slices/queues";
import {
  chatTick,
  fetchChatThreads,
  selectChatUnread,
  useTeamChatStream,
} from "@/store/slices/team-chat";
import { playChatTone } from "@/services/team-chat/playChatTone";
import { Header } from "../Header/Header";
import { activeNavPath } from "../navMatch";
import { Sidebar, type NavEntry } from "../Sidebar";

/** From this width the menu stands beside the page. The classes below use the same number. */
const WIDE = 1100;

function AccountLine({ link, children }: { link: string; children: ReactNode }) {
  return (
    <div className="mb-4">
      <Notice
        tone="warn"
        action={
          <Link to="/account" className="shrink-0 font-bold underline">
            {link}
          </Link>
        }
      >
        {children}
      </Notice>
    </div>
  );
}

export function DashboardLayout({
  items,
  displayName,
  roleLabel,
  onSignOut,
}: {
  items: NavEntry[];
  displayName: string;
  roleLabel: string;
  onSignOut: () => void;
}) {
  const [open, setOpen] = useState(false);
  const { pathname, search, key } = useLocation();
  const account = useAuthState().session?.account;
  const admin = account?.accountType === "admin";
  const recovery = useAppSelector(selectRecovery);
  const dispatch = useAppDispatch();
  const counts = useQueueCounts(items.flatMap((item) => item.queue ?? []));
  const canChat = useCan()("team-chat:use");
  const unread = useAppSelector(selectChatUnread);
  const me = account?.id;
  useTeamChatStream((event) => {
    if (event.type === "message.created" && event.message && event.message.authorId !== me) {
      playChatTone();
    }
    void dispatch(fetchChatThreads());
    dispatch(chatTick());
  });
  useEffect(() => {
    if (canChat) void dispatch(fetchChatThreads());
  }, [canChat, dispatch]);
  const menu = items.map((item) =>
    item.path === "/team-chat" && unread ? { ...item, badge: unread } : item,
  );
  const main = useRef<HTMLElement>(null);
  const menuButton = useRef<HTMLButtonElement>(null);
  const frame = useRef<HTMLDivElement>(null);
  const shown = useRef(pathname);

  useEffect(() => {
    if (admin) void dispatch(fetchRecoveryStatus());
  }, [admin, dispatch]);

  useEffect(() => {
    // Also for the menu item of the page that is open: that changes only the key.
    const fromMenu = document.activeElement!.closest("[data-slot=app-sidebar]") !== null;
    setOpen(false);
    if (shown.current === pathname && !fromMenu) return;
    shown.current = pathname;
    // The link that was pressed is gone, so the keyboard goes on at the top of the new page.
    main.current!.scrollTop = 0;
    main.current!.focus({ preventScroll: true });
  }, [pathname, key]);

  useEffect(() => {
    if (!open) return;
    frame.current!.querySelector<HTMLElement>("nav a")?.focus();
    // On a wide window the menu always stands beside the page, which must work then.
    function onResize() {
      if (window.innerWidth >= WIDE) setOpen(false);
    }
    window.addEventListener("resize", onResize);
    return () => window.removeEventListener("resize", onResize);
  }, [open]);

  function closeMenu() {
    // The page behind the menu is inert until React has drawn it again.
    flushSync(() => setOpen(false));
    menuButton.current!.focus();
  }

  return (
    // relative: sr-only is position:absolute, so this frame must be the containing block or those nodes stretch the document.
    <div
      ref={frame}
      className="relative flex h-dvh overflow-hidden bg-canvas"
      onKeyDown={(event) => {
        if (open && event.key === "Escape") closeMenu();
      }}
    >
      <a
        href="#content"
        className="sr-only z-50 rounded-sm bg-paper px-4 py-2 text-sm font-bold text-mid focus:not-sr-only focus:absolute focus:top-3 focus:left-3"
        onClick={(event) => {
          event.preventDefault();
          main.current!.focus();
        }}
      >
        Skip to the page
      </a>
      <Sidebar
        items={menu}
        current={activeNavPath(
          items.map((item) => item.path),
          pathname,
          search,
        )}
        counts={counts}
        open={open}
        displayName={displayName}
        roleLabel={roleLabel}
        onSignOut={onSignOut}
      />
      {open ? (
        <button
          type="button"
          aria-label="Close menu"
          className="fixed inset-0 z-30 cursor-pointer bg-black/45 min-[1100px]:hidden"
          onClick={closeMenu}
        />
      ) : null}
      <div inert={open} className="flex min-w-0 flex-1 flex-col">
        <Header open={open} menuRef={menuButton} onMenu={() => setOpen(true)} />
        <main
          ref={main}
          id="content"
          tabIndex={-1}
          className="min-h-0 flex-1 overflow-y-auto px-4 py-5 outline-none min-[1100px]:px-7 min-[1100px]:py-6"
        >
          {account ? (
            // Always there, because a screen reader can miss a region that arrives with its text.
            <div role="status" className="mx-auto max-w-[1440px] empty:absolute">
              {pathname === "/account" ? null : (
                <>
                  {account.emailConfirmed === false ? (
                    <AccountLine link="Add your address">
                      Alerts cannot reach you, because you have no confirmed email address.
                    </AccountLine>
                  ) : null}
                  {admin && recovery.data?.left === 0 ? (
                    <AccountLine link="Create recovery codes">
                      You have no recovery codes. Without them you cannot sign in when SMS is down.
                    </AccountLine>
                  ) : null}
                </>
              )}
            </div>
          ) : null}
          {/* A new page for each path, so that text typed for one record never stays for the next. */}
          <Outlet key={pathname} />
        </main>
      </div>
    </div>
  );
}
