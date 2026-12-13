import { useEffect, useRef } from "react";
import { useSelector } from "react-redux";
import { supportSocketUrl } from "@/services/support";
import { useAppDispatch } from "@/store/hooks";
import { selectAuth } from "@/store/slices/auth/authSelectors";
import { fetchCase, fetchCases } from "./supportThunks";

export function useSupportStream(scope: { page?: number; caseId?: string }) {
  const token = useSelector(selectAuth).session?.accessToken;
  const dispatch = useAppDispatch();
  const tokenRef = useRef(token);
  const scopeRef = useRef(scope);
  tokenRef.current = token;
  scopeRef.current = scope;

  useEffect(() => {
    if (!token || typeof WebSocket === "undefined") return;
    let socket: WebSocket | null = null;
    let stopped = false;
    let attempt = 0;
    let timer = 0;

    const connect = () => {
      if (stopped) return;
      socket = new WebSocket(supportSocketUrl(token));
      socket.onopen = () => {
        attempt = 0;
        socket?.send(JSON.stringify({ type: "auth", accessToken: tokenRef.current }));
      };
      socket.onmessage = (event) => {
        const data = typeof event.data === "string" ? event.data : "";
        if (!data.includes("case.updated") && !data.includes("message.created")) return;
        const current = scopeRef.current;
        if (current.page != null) {
          const request = fetchCases({ page: current.page, size: 25 });
          void dispatch(request);
        }
        if (current.caseId) {
          const request = fetchCase(current.caseId);
          void dispatch(request);
        }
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
  }, [dispatch, token]);
}
