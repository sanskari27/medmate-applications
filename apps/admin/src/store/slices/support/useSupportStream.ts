import { useEffect, useRef } from "react";
import { useSelector } from "react-redux";
import { supportSocketUrl } from "@/services/support";
import { selectAuth } from "@/store/slices/auth/authSelectors";

/** Calls `onUpdate` when a case or a message changed on the server. */
export function useSupportStream(onUpdate: () => void) {
  const token = useSelector(selectAuth).session?.accessToken;
  const tokenRef = useRef(token);
  const updateRef = useRef(onUpdate);
  tokenRef.current = token;
  updateRef.current = onUpdate;

  useEffect(() => {
    if (!token || typeof WebSocket === "undefined") return;
    let socket: WebSocket | null = null;
    let stopped = false;
    let attempt = 0;
    let timer = 0;

    const connect = () => {
      if (stopped) return;
      socket = new WebSocket(supportSocketUrl());
      socket.onopen = () => {
        attempt = 0;
        socket?.send(JSON.stringify({ type: "auth", accessToken: tokenRef.current }));
      };
      socket.onmessage = (event) => {
        const data = typeof event.data === "string" ? event.data : "";
        if (data.includes("case.updated") || data.includes("message.created")) updateRef.current();
      };
      socket.onclose = () => {
        if (stopped) return;
        attempt += 1;
        timer = window.setTimeout(connect, Math.min(10000, 500 * attempt));
      };
    };

    connect();
    return () => {
      stopped = true;
      window.clearTimeout(timer);
      socket?.close();
    };
  }, [token]);
}
