import { useEffect, useRef } from "react";
import { playChime, playOrderRing } from "@/libs/utils/notificationUtils/sound";
import { openNotificationStream } from "@/services/notifications";
import { useAppDispatch } from "@/store/hooks";
import { useAuthState } from "@/store/slices/auth";
import {
  inboxReset,
  loadNotifications,
  noticeReceived,
  noticesCleared,
} from "@/store/slices/notifications";

export function useNotificationStream() {
  const token = useAuthState().session?.accessToken;
  const dispatch = useAppDispatch();
  const tokenRef = useRef(token);
  tokenRef.current = token;

  useEffect(() => {
    if (!token) {
      dispatch(inboxReset());
      return;
    }
    const abort = new AbortController();
    let stopped = false;
    let attempt = 0;
    let timer = 0;

    const run = async () => {
      try {
        await dispatch(loadNotifications());
        const current = tokenRef.current;
        if (!current || stopped) return;
        await openNotificationStream(
          current,
          (event) => {
            if (event.type === "notification.created") {
              dispatch(noticeReceived(event.notification));
              if (event.notification.type === "order_new") playOrderRing();
              else playChime();
              return;
            }
            dispatch(noticesCleared({ ids: event.ids, all: event.all }));
          },
          abort.signal,
        );
      } catch {
        // The next loop reconnects and reloads the list.
      }
      if (stopped) return;
      attempt += 1;
      timer = window.setTimeout(
        () => {
          void run();
        },
        Math.min(10_000, 500 * attempt),
      );
    };

    void run();
    return () => {
      stopped = true;
      abort.abort();
      window.clearTimeout(timer);
    };
  }, [dispatch, token]);
}
