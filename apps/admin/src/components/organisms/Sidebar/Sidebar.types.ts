import type { QueueKey } from "@/libs/types/queues";

/** The nine groups of 04, in their order. A group without an item is not shown. */
export const MENU_GROUPS = [
  "Today",
  "Orders",
  "Pharmacies",
  "Customers",
  "Riders",
  "Clinical",
  "Money",
  "Growth and support",
  "Platform",
] as const;

export type MenuGroup = (typeof MENU_GROUPS)[number];

export type NavEntry = {
  /** Can hold a query, for a filtered view of a list such as "/orders?status=STUCK". */
  path: string;
  label: string;
  group: MenuGroup;
  /** Shows the number of open items. */
  queue?: QueueKey;
  /** Unread Team Chat messages. */
  badge?: number;
};

export type SidebarProps = {
  /** In the order of the groups. */
  items: NavEntry[];
  /** The path of the active entry. */
  current: string | undefined;
  /** null: the count could not be loaded. */
  counts: Partial<Record<QueueKey, number | null>>;
  open: boolean;
  displayName: string;
  roleLabel: string;
  onSignOut: () => void;
};
