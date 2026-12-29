import { useId, type ReactNode } from "react";
import { Link, NavLink } from "react-router-dom";
import { Box } from "@medmate/ui";
import {
  IconBike,
  IconDashboard,
  IconHelp,
  IconLogout,
  IconReceipt,
  IconRx,
  IconSliders,
  IconStore,
  IconUsers,
  IconWallet,
} from "@/components/atoms/Icon";
import { cn } from "@/libs/utils/className";
import { MENU_GROUPS, type MenuGroup, type SidebarProps } from "./Sidebar.types";

const icons: Record<MenuGroup, ReactNode> = {
  Today: <IconDashboard size={16} />,
  Orders: <IconReceipt size={16} />,
  Pharmacies: <IconStore size={16} />,
  Customers: <IconUsers size={16} />,
  Riders: <IconBike size={16} />,
  Clinical: <IconRx size={16} />,
  Money: <IconWallet size={16} />,
  "Growth and support": <IconHelp size={16} />,
  Platform: <IconSliders size={16} />,
};

function BrandMark() {
  const gradientId = useId().replace(/:/g, "");
  return (
    <Box className="grid h-[38px] w-[38px] shrink-0 place-items-center rounded-[10px] bg-paper shadow-[0_4px_12px_#00000040]">
      <svg width={24} height={24} viewBox="0 0 40 40" fill="none" aria-hidden>
        <defs>
          <linearGradient
            id={gradientId}
            x1="6"
            y1="4"
            x2="34"
            y2="36"
            gradientUnits="userSpaceOnUse"
          >
            <stop stopColor="#4A9E6E" />
            <stop offset="1" stopColor="#1B3D29" />
          </linearGradient>
        </defs>
        <path
          d="M20 3.5C12.5 3.5 6.5 9.3 6.5 17c0 8.6 10.7 17.3 12.7 18.8a1.4 1.4 0 0 0 1.6 0C22.8 34.3 33.5 25.6 33.5 17 33.5 9.3 27.5 3.5 20 3.5Z"
          fill={`url(#${gradientId})`}
        />
        <circle cx="20" cy="16.5" r="8.7" fill="#fff" />
        <path d="M18 10.5h4V14h3.5v4H22v3.5h-4V18h-3.5v-4H18z" fill="#2F7D52" />
        <circle cx="27" cy="9" r="3" fill="#D9A648" stroke="#fff" strokeWidth="1.4" />
      </svg>
    </Box>
  );
}

function Count({ value }: { value: number | null }) {
  return (
    <span className={cn("ml-auto text-xs tabular-nums", value ? "text-mint" : "text-white/60")}>
      <span aria-hidden>{value ?? "–"}</span>
      <span className="sr-only">{value === null ? ", count not known" : `, ${value} waiting`}</span>
    </span>
  );
}

export function Sidebar({
  items,
  current,
  counts,
  open,
  displayName,
  roleLabel,
  onSignOut,
}: SidebarProps) {
  const id = useId();
  const initial = (displayName.trim()[0] || "P").toUpperCase();
  return (
    <div
      data-slot="app-sidebar"
      className={cn(
        "flex h-dvh w-[248px] shrink-0 flex-col bg-sidebar text-white max-[1099px]:fixed max-[1099px]:top-0 max-[1099px]:left-0 max-[1099px]:z-40 max-[1099px]:transition-[translate,visibility] max-[1099px]:duration-200 motion-reduce:transition-none",
        // Hidden, not only moved away: its links must not take the focus while it is closed.
        !open && "max-[1099px]:invisible max-[1099px]:-translate-x-full",
      )}
    >
      <div className="flex items-center gap-2.5 px-4 pt-4 pb-3">
        <BrandMark />
        <span className="leading-tight">
          <span className="block text-[15px] font-extrabold">
            <span className="text-gold">Namma</span> MedMate
          </span>
          <span className="text-xs text-white/70">Admin portal</span>
        </span>
      </div>
      <nav
        data-slot="nav"
        aria-label="Main"
        className="flex min-h-0 flex-1 flex-col gap-3 overflow-y-auto px-2.5 py-2"
      >
        {MENU_GROUPS.map((group, index) => {
          const entries = items.filter((item) => item.group === group);
          if (entries.length === 0) return null;
          return (
            <div key={group} role="group" aria-labelledby={`${id}-${index}`}>
              <div
                id={`${id}-${index}`}
                data-slot="nav-section-label"
                className="flex items-center gap-2.5 px-2 pb-0.5 text-xs font-semibold text-[#9ccfb0]"
              >
                {icons[group]}
                {group}
              </div>
              {entries.map((item) => (
                <Link
                  key={item.path}
                  to={item.path}
                  aria-current={item.path === current ? "page" : undefined}
                  className={cn(
                    "flex h-[30px] items-center gap-2 rounded-xs pr-2.5 pl-[34px] text-[13.5px]",
                    item.path === current
                      ? "bg-white/[0.14] font-semibold text-white"
                      : "text-white/80 hover:bg-white/[0.07] hover:text-white",
                  )}
                >
                  {item.label}
                  {item.queue && counts[item.queue] !== undefined ? (
                    <Count value={counts[item.queue]!} />
                  ) : null}
                  {item.badge ? <Count value={item.badge} /> : null}
                </Link>
              ))}
            </div>
          );
        })}
      </nav>
      <div className="flex items-center gap-2.5 border-t border-white/10 px-4 py-3">
        <NavLink
          to="/account"
          className="flex min-w-0 flex-1 items-center gap-2.5 rounded-sm hover:bg-white/[0.07] aria-[current=page]:bg-white/[0.14]"
        >
          <span
            aria-hidden
            className="grid size-8 shrink-0 place-items-center rounded-sm bg-mint text-sm font-extrabold text-deep"
          >
            {initial}
          </span>
          <span className="min-w-0 flex-1 text-[13px] leading-snug">
            <span className="block truncate font-semibold">
              <span className="sr-only">Your account: </span>
              {displayName}
            </span>
            {roleLabel ? (
              <span className="block truncate text-xs text-white/70">
                <span className="sr-only">, </span>
                {roleLabel}
              </span>
            ) : null}
          </span>
        </NavLink>
        <button
          type="button"
          title="Log out"
          aria-label="Log out"
          onClick={onSignOut}
          className="grid size-8 shrink-0 cursor-pointer place-items-center rounded-sm text-white/80 hover:bg-white/10 hover:text-white"
        >
          <IconLogout size={17} />
        </button>
      </div>
    </div>
  );
}
