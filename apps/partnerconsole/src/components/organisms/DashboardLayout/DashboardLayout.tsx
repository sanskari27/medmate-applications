import { cn } from "@/libs/utils/className";
import { unlockNoticeSound } from "@/libs/utils/notificationUtils/sound";
import { useNotificationStream } from "@/hooks/useNotificationStream";
import { Box, Button, Stack } from "@medmate/ui";
import { useEffect, useState } from "react";
import { Outlet, useLocation } from "react-router-dom";
import { Header } from "../Header/Header";
import { PageChromeProvider, usePageChromeState } from "../PageChrome/PageChromeContext";
import { Sidebar, type NavEntry } from "../Sidebar";
import { activeNavItem } from "../Sidebar/navMatch";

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
  const [rail, setRail] = useState(false);
  const location = useLocation();
  const current = activeNavItem(items, location.pathname) ?? items[0];
  useNotificationStream();

  useEffect(() => {
    const item = activeNavItem(items, location.pathname);
    if (item?.title) {
      document.title = `${item.title} · Medmate Partner Console`;
    }
  }, [items, location.pathname]);

  useEffect(() => {
    const unlock = () => unlockNoticeSound();
    window.addEventListener("pointerdown", unlock);
    window.addEventListener("keydown", unlock);
    return () => {
      window.removeEventListener("pointerdown", unlock);
      window.removeEventListener("keydown", unlock);
    };
  }, []);

  if (!current) return null;

  function navigateTo(_path: string) {
    setOpen(false);
  }

  return (
    <PageChromeProvider>
      <Stack className="relative h-dvh overflow-hidden bg-canvas">
        <a
          href="#main-content"
          className="absolute top-[-100px] left-3 z-[60] rounded-sm bg-paper px-3 py-2 text-13 font-bold text-dark shadow-pop focus:top-3"
        >
          Skip to main content
        </a>
        {open ? (
          <Button
            variant="ghost"
            aria-label="Close menu"
            className="fixed inset-0 z-30 h-full w-full rounded-none border-0 bg-black/45 p-0 shadow-none hover:border-0 hover:bg-black/45 hover:text-transparent focus-visible:shadow-none active:translate-y-0 min-[1100px]:hidden"
            onClick={() => setOpen(false)}
          />
        ) : null}
        <div
          className={cn(
            "grid h-dvh grid-cols-1 gap-0 overflow-hidden min-[1100px]:grid-cols-[248px_minmax(0,1fr)]",
            rail && "min-[1100px]:grid-cols-[74px_minmax(0,1fr)]",
          )}
        >
          <Sidebar
            items={items}
            currentPath={location.pathname}
            open={open}
            rail={rail}
            displayName={displayName}
            roleLabel={roleLabel}
            onNavigate={navigateTo}
            onSignOut={onSignOut}
          />
          <Stack className="h-dvh min-w-0">
            <DashboardHeader
              fallbackTitle={current.title}
              fallbackSub={current.sub}
              rail={rail}
              onMenu={() => setOpen((value) => !value)}
              onToggleRail={() => setRail((value) => !value)}
            />
            <Box
              id="main-content"
              tabIndex={-1}
              className="min-h-0 flex-1 overflow-y-auto bg-canvas px-3 pt-3.5 pb-[max(28px,env(safe-area-inset-bottom))] outline-none min-[768px]:px-4 min-[768px]:pt-[18px] min-[768px]:pb-9 min-[1100px]:px-6 min-[1100px]:pt-[22px] min-[1100px]:pb-10"
            >
              <Outlet />
            </Box>
          </Stack>
        </div>
      </Stack>
    </PageChromeProvider>
  );
}

function DashboardHeader({
  fallbackTitle,
  fallbackSub,
  rail,
  onMenu,
  onToggleRail,
}: {
  fallbackTitle: string;
  fallbackSub: string;
  rail: boolean;
  onMenu: () => void;
  onToggleRail: () => void;
}) {
  const chrome = usePageChromeState();
  return (
    <Header
      title={chrome?.title ?? fallbackTitle}
      sub={chrome?.sub ?? fallbackSub}
      rail={rail}
      onMenu={onMenu}
      onToggleRail={onToggleRail}
    />
  );
}
