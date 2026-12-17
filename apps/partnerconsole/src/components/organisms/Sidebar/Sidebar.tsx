import { useEffect, useId, useMemo, useState } from "react";
import { NavLink } from "react-router-dom";
import { Box, Button, Stack, Text } from "@medmate/ui";
import { IconLogout } from "@/components/atoms/Icon";
import { cn } from "@/libs/utils/className";
import { isNavActive } from "./navMatch";
import type { NavEntry, SidebarProps } from "./Sidebar.types";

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

type NavSection = { key: string; label?: string; items: NavEntry[] };

function groupNav(items: NavEntry[]): NavSection[] {
  const sections: NavSection[] = [];
  for (const item of items) {
    if (item.group) {
      sections.push({ key: item.group, label: item.group, items: [item] });
      continue;
    }
    const last = sections[sections.length - 1];
    if (!last || !last.label) {
      sections.push({ key: item.path, label: undefined, items: [item] });
    } else {
      last.items.push(item);
    }
  }
  return sections;
}

export function Sidebar({
  items,
  currentPath,
  open,
  rail,
  displayName,
  roleLabel,
  onNavigate,
  onSignOut,
}: SidebarProps) {
  const initial = (displayName.trim()[0] || "P").toUpperCase();
  const sections = useMemo(() => groupNav(items), [items]);
  const [collapsed, setCollapsed] = useState<Record<string, boolean>>({});

  useEffect(() => {
    const activeSection = sections.find((section) =>
      section.items.some((item) => isNavActive(item.path, currentPath)),
    );
    if (!activeSection?.label) return;
    setCollapsed((current) =>
      current[activeSection.label!] ? { ...current, [activeSection.label!]: false } : current,
    );
  }, [currentPath, sections]);

  function toggleGroup(label: string) {
    setCollapsed((current) => ({ ...current, [label]: !current[label] }));
  }

  return (
    <Stack
      data-slot="app-sidebar"
      className={cn(
        "h-dvh w-[248px] shrink-0 overflow-x-hidden border-r border-black/20 bg-[linear-gradient(180deg,#10301d,#0c2516)] text-white max-[1099px]:fixed max-[1099px]:top-0 max-[1099px]:left-0 max-[1099px]:z-40 max-[1099px]:-translate-x-[105%] max-[1099px]:transition-transform max-[1099px]:duration-[180ms] max-[1099px]:ease-[ease] motion-reduce:transition-none",
        rail && "min-[1100px]:w-[74px] min-[1100px]:justify-self-start",
        open && "max-[1099px]:translate-x-0",
      )}
    >
      <Stack
        direction="row"
        align="center"
        className={cn("h-[72px] gap-2.5 overflow-hidden px-[18px]")}
      >
        <BrandMark />
        <span className={cn("block min-w-0 flex-1 leading-[1.5]", rail && "min-[1100px]:hidden")}>
          <Text
            as="span"
            className="block font-display text-[15px] font-extrabold tracking-[-0.01em] text-white"
          >
            <span className="text-gold">Namma</span> MedMate
          </Text>
          <Text as="span" className="text-xs font-bold tracking-[0.12em] text-mint uppercase">
            Partner Console
          </Text>
        </span>
      </Stack>
      <Stack
        id="partner-nav"
        data-slot="nav"
        className={cn("min-h-0 flex-1 gap-0.5 overflow-y-auto px-3 py-1.5")}
      >
        {sections.map((section) => {
          const isCollapsed = Boolean(section.label && collapsed[section.label]);
          const hasActive = section.items.some((item) => isNavActive(item.path, currentPath));
          const hideItems = isCollapsed && !rail;
          return (
            <span key={section.key} className="block">
              {section.label ? (
                <button
                  type="button"
                  aria-expanded={!isCollapsed}
                  aria-label={`${isCollapsed ? "Expand" : "Collapse"} ${section.label} section`}
                  onClick={() => toggleGroup(section.label!)}
                  className={cn(
                    "mt-3 mb-1 flex w-full items-center gap-2 overflow-hidden rounded-[10px] px-2 py-1.5 text-left hover:bg-[#ffffff0a]",
                    rail &&
                      "min-[1100px]:pointer-events-none min-[1100px]:mt-1 min-[1100px]:mb-px min-[1100px]:h-px min-[1100px]:rounded-none min-[1100px]:bg-white/20 min-[1100px]:p-0 min-[1100px]:[&>*]:hidden",
                    hasActive && isCollapsed && "bg-[#ffffff10]",
                  )}
                >
                  <Text
                    as="span"
                    data-slot="nav-section-label"
                    className={cn(
                      "text-[10px] font-extrabold tracking-[0.16em] text-mint/60 uppercase",
                      hasActive && "text-mint",
                    )}
                  >
                    {section.label}
                  </Text>
                  <span aria-hidden className="h-px min-w-3 flex-1 bg-white/15" />
                  <svg
                    width={14}
                    height={14}
                    viewBox="0 0 24 24"
                    fill="none"
                    stroke="currentColor"
                    strokeWidth={1.8}
                    strokeLinecap="round"
                    strokeLinejoin="round"
                    aria-hidden
                    className={cn(
                      "shrink-0 text-mint/55",
                      isCollapsed && "-rotate-90",
                      hasActive && "text-mint",
                    )}
                  >
                    <path d="m6 9 6 6 6-6" />
                  </svg>
                </button>
              ) : null}
              {hideItems ? null : (
                <span className="block">
                  {section.items.map((item) => {
                    const active = isNavActive(item.path, currentPath);
                    return (
                      <Button
                        key={item.path}
                        asChild
                        variant="ghost"
                        title={rail ? item.label : undefined}
                        className={cn(
                          "relative h-auto w-full justify-start gap-[11px] rounded-[10px] border-0 bg-transparent px-3 py-2 text-left text-[13px] font-semibold text-[#ffffffa8] shadow-none hover:bg-[#ffffff12] hover:text-white active:translate-y-0",
                          active &&
                            "bg-[#ffffff1a] font-bold text-white before:absolute before:top-1/2 before:-left-3 before:h-[18px] before:w-[3px] before:-translate-y-1/2 before:rounded-r-[3px] before:bg-mint before:content-['']",
                        )}
                      >
                        <NavLink
                          to={item.path}
                          aria-current={active ? "page" : undefined}
                          onClick={() => onNavigate(item.path)}
                        >
                          <Box
                            className={cn(
                              "grid h-5 w-5 shrink-0 place-items-center",
                              active ? "opacity-100" : "opacity-80",
                            )}
                          >
                            {item.icon}
                          </Box>
                          <span className={cn(rail && "min-[1100px]:sr-only")}>{item.label}</span>
                          {item.badge ? (
                            <span className="ml-auto grid min-h-[18px] min-w-[18px] place-items-center rounded-full bg-gold px-1.5 text-[10px] font-extrabold text-deep">
                              {item.badge > 99 ? "99+" : item.badge}
                            </span>
                          ) : null}
                        </NavLink>
                      </Button>
                    );
                  })}
                </span>
              )}
            </span>
          );
        })}
      </Stack>
      <Stack className={cn("border-t border-white/[0.09] px-3.5 pt-3.5 pb-1")}>
        <Stack
          direction="row"
          align="center"
          className={cn("gap-2.5", rail && "min-[1100px]:flex-col min-[1100px]:items-start")}
        >
          <Box
            title={displayName}
            className="grid h-[34px] w-[34px] shrink-0 place-items-center rounded-[10px] bg-mint font-display text-[14px] font-extrabold text-deep"
          >
            {initial}
          </Box>
          <Stack className={cn("min-w-0 flex-1", rail && "min-[1100px]:hidden")}>
            <Text as="span" className="truncate text-[12.5px] leading-[1.3] font-bold text-white">
              {displayName}
            </Text>
            <Text as="span" className="block text-xs leading-[1.3] font-medium text-[#ffffff73]">
              {roleLabel}
            </Text>
          </Stack>
          <button
            type="button"
            title="Log out"
            aria-label="Log out"
            onClick={onSignOut}
            className={cn(
              "ml-auto grid h-[30px] w-[30px] shrink-0 place-items-center rounded-sm border border-white/[0.14] bg-[#ffffff0d] text-[#ffffffb3] hover:border-[#dc262680] hover:bg-[#dc262640] hover:text-white",
              rail && "min-[1100px]:ml-0",
            )}
          >
            <IconLogout size={17} />
          </button>
        </Stack>
        <Text
          as="span"
          className={cn(
            "block w-full px-1 pt-2.5 pb-3 text-center text-[11px] leading-[1.4] whitespace-nowrap text-white/45",
            rail && "min-[1100px]:hidden",
          )}
        >
          © 2026 Medmate India Technology
        </Text>
      </Stack>
    </Stack>
  );
}
