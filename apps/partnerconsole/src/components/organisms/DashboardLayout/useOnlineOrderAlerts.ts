import { useEffect, useRef } from "react";
import { chimeNewOrder, pendingCount, shouldChime } from "@/libs/utils/onlineOrdersUtils/model";
import { useAppDispatch, useAppSelector } from "@/store/hooks";
import { loadOnlineOrders, selectOnlineOrderRows } from "@/store/slices/onlineOrders";
import type { NavEntry } from "../Sidebar";

export function useOnlineOrderAlerts<T extends NavEntry>(items: T[]): T[] {
  const dispatch = useAppDispatch();
  const orders = useAppSelector(selectOnlineOrderRows);
  const hasOnline = items.some((item) => item.path === "/online-orders");
  const previous = useRef<number | null>(null);

  useEffect(() => {
    if (!hasOnline) return;
    void dispatch(loadOnlineOrders());
    /* v8 ignore start */
    if (import.meta.env.VITEST) return;
    const timer = window.setInterval(() => void dispatch(loadOnlineOrders()), 10_000);
    return () => window.clearInterval(timer);
    /* v8 ignore stop */
  }, [hasOnline, dispatch]);

  const pending = pendingCount(orders);
  useEffect(() => {
    if (!hasOnline) return;
    if (shouldChime(previous.current, pending)) chimeNewOrder();
    previous.current = pending;
  }, [hasOnline, pending]);

  if (!hasOnline) return items;
  return withOnlineBadge(items, pending);
}

export function withOnlineBadge<T extends NavEntry>(items: T[], pending: number): T[] {
  if (pending === 0) return items;
  return items.map((item) => (item.path === "/online-orders" ? { ...item, badge: pending } : item));
}
