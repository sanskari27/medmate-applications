import { Button, Heading, Stack, Text } from "@medmate/ui";
import { IconMenu } from "@/components/atoms/Icon";
import { useSetPageActionsHost } from "@/components/organisms/PageChrome/PageChromeContext";
import { ExportCsvButton } from "./ExportCsvButton";
import { NewSaleButton } from "./NewSaleButton";
import { NotificationBell } from "./NotificationBell";

export type HeaderProps = {
  title: string;
  sub: string;
  rail: boolean;
  onMenu: () => void;
  onToggleRail: () => void;
};

export function Header({ title, sub, rail, onMenu, onToggleRail }: HeaderProps) {
  const setActionsHost = useSetPageActionsHost();
  return (
    <Stack
      data-slot="app-header"
      direction="row"
      align="center"
      className="h-[60px] gap-4 border-b border-line bg-paper px-6 max-[1099px]:gap-2.5 max-[1099px]:px-4 max-[767px]:h-auto max-[767px]:flex-wrap max-[767px]:gap-2 max-[767px]:px-3 max-[767px]:pt-[max(10px,env(safe-area-inset-top))] max-[767px]:pb-2.5"
    >
      <Button
        variant="ghost"
        aria-expanded={!rail}
        aria-label={rail ? "Expand sidebar" : "Collapse sidebar"}
        className="hidden h-9 w-9 rounded-sm border-line p-0 text-ink-2 hover:border-line-2 hover:bg-wash-2 min-[1100px]:grid"
        onClick={onToggleRail}
      >
        <svg
          width={18}
          height={18}
          viewBox="0 0 24 24"
          fill="none"
          stroke="currentColor"
          strokeWidth={1.8}
          strokeLinecap="round"
          strokeLinejoin="round"
          aria-hidden
        >
          <rect x="3" y="4" width="7" height="16" rx="1.5" />
          <path d="M14 8h7M14 12h7M14 16h5" />
        </svg>
      </Button>
      <Button
        variant="ghost"
        aria-label="Menu"
        className="hidden h-9 w-9 rounded-sm border-line p-0 text-ink-2 hover:border-line-2 hover:bg-wash-2 max-[1099px]:grid max-[767px]:h-11"
        onClick={onMenu}
      >
        <IconMenu size={18} />
      </Button>
      <Stack className="min-w-0">
        <Heading
          level={1}
          className="truncate text-2xl font-bold tracking-[-0.01em] max-[767px]:text-base"
        >
          {title}
        </Heading>
        <Text as="span" variant="caption" className="truncate text-13 leading-[1.5] font-medium">
          {sub}
        </Text>
      </Stack>
      <Stack direction="row" align="center" className="ml-auto shrink-0 gap-2">
        <div ref={setActionsHost ?? undefined} className="flex items-center gap-2 empty:hidden" />
        <NotificationBell />
        <ExportCsvButton />
        <NewSaleButton />
      </Stack>
    </Stack>
  );
}
