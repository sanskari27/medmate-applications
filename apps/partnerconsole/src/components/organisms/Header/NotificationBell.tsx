import { useEffect, useRef, useState } from "react";
import { Link } from "react-router-dom";
import { Button, Stack, Text } from "@medmate/ui";
import { IconBell, IconX } from "@/components/atoms/Icon";
import { ctaLabel, noticeWhen } from "@/libs/utils/notificationUtils";
import { stopOrderRing } from "@/libs/utils/notificationUtils/sound";
import { useAppDispatch, useAppSelector } from "@/store/hooks";
import {
  clearAllNotificationsRequest,
  clearNotificationRequest,
  selectNotificationCount,
  selectNotifications,
} from "@/store/slices/notifications";

export function NotificationBell() {
  const dispatch = useAppDispatch();
  const notices = useAppSelector(selectNotifications);
  const count = useAppSelector(selectNotificationCount);
  const [open, setOpen] = useState(false);
  const root = useRef<HTMLDivElement>(null);

  useEffect(() => {
    if (!open) return;
    const onPointer = (event: MouseEvent) => {
      if (!root.current?.contains(event.target as Node)) setOpen(false);
    };
    const onKey = (event: KeyboardEvent) => {
      if (event.key === "Escape") setOpen(false);
    };
    document.addEventListener("mousedown", onPointer);
    document.addEventListener("keydown", onKey);
    return () => {
      document.removeEventListener("mousedown", onPointer);
      document.removeEventListener("keydown", onKey);
    };
  }, [open]);

  function closeNotice(id: string, type: string) {
    if (type === "order_new") stopOrderRing();
    void dispatch(clearNotificationRequest(id));
  }

  return (
    <div ref={root} className="relative">
      <Button
        type="button"
        variant="ghost"
        aria-label="Notifications"
        aria-expanded={open}
        className="relative h-9 w-9 rounded-sm border-line p-0 text-ink-2 hover:border-line-2 hover:bg-wash-2 max-[767px]:h-11"
        onClick={() => setOpen((value) => !value)}
      >
        <IconBell size={18} />
        {count > 0 ? (
          <Text
            as="span"
            className="absolute -top-1 -right-1 grid h-4 min-w-4 place-items-center rounded-full bg-rose px-1 text-[10px] font-bold text-white"
          >
            {count > 99 ? "99+" : count}
          </Text>
        ) : null}
      </Button>
      {open ? (
        <Stack
          role="dialog"
          aria-label="Notifications"
          className="absolute top-[calc(100%+8px)] right-0 z-50 max-h-[min(480px,calc(100dvh-96px))] w-[min(360px,calc(100vw-24px))] gap-2 rounded-lg border border-line bg-paper p-3 shadow-pop"
        >
          <Stack direction="row" align="center" justify="between" className="shrink-0 gap-2">
            <Text className="text-13 font-bold">Notifications</Text>
            {count > 0 ? (
              <Button
                type="button"
                variant="ghost"
                className="h-7 rounded-full px-2.5 text-12"
                onClick={() => {
                  stopOrderRing();
                  void dispatch(clearAllNotificationsRequest());
                }}
              >
                Clear all
              </Button>
            ) : null}
          </Stack>
          {notices.length === 0 ? (
            <Text variant="caption">No notifications</Text>
          ) : (
            <Stack className="min-h-0 gap-2 overflow-y-auto overscroll-contain">
              {notices.map((notice) => {
                const cta = ctaLabel(notice.type);
                return (
                  <Stack
                    key={notice.id}
                    className="shrink-0 gap-1 rounded-md border border-line bg-wash-2 p-2.5"
                  >
                    <Stack direction="row" align="start" justify="between" className="gap-2">
                      <Text className="text-13 font-bold">{notice.title}</Text>
                      <Button
                        type="button"
                        variant="ghost"
                        aria-label={`Clear ${notice.title}`}
                        className="h-7 w-7 shrink-0 rounded-sm p-0"
                        onClick={() => closeNotice(notice.id, notice.type)}
                      >
                        <IconX size={14} />
                      </Button>
                    </Stack>
                    <Text variant="caption">{notice.body}</Text>
                    <Stack direction="row" align="center" justify="between" className="gap-2">
                      <Text variant="caption">{noticeWhen(notice.createdAt)}</Text>
                      {cta ? (
                        <Link
                          to={notice.href}
                          className="text-12 font-bold text-dark"
                          onClick={() => {
                            if (notice.type === "order_new") stopOrderRing();
                            setOpen(false);
                          }}
                        >
                          {cta}
                        </Link>
                      ) : null}
                    </Stack>
                  </Stack>
                );
              })}
            </Stack>
          )}
        </Stack>
      ) : null}
    </div>
  );
}
