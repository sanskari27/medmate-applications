import { useEffect, useRef } from "react";
import { supportSocketUrl } from "@/screens/support/model/supportSocket";
import { useAppDispatch, useAppSelector } from "@/store/hooks";
import { useAuthState } from "@/store/slices/auth";
import { loadCase, loadCases, selectCasesQuery, selectOpenCaseId } from "@/store/slices/support";

export function useSupportStream() {
  const token = useAuthState().session?.accessToken;
  const dispatch = useAppDispatch();
  const casesQuery = useAppSelector(selectCasesQuery);
  const openId = useAppSelector(selectOpenCaseId);
  const tokenRef = useRef(token);
  const queryRef = useRef(casesQuery);
  const openRef = useRef(openId);
  tokenRef.current = token;
  queryRef.current = casesQuery;
  openRef.current = openId;

  useEffect(() => {
    if (!token || typeof WebSocket === "undefined") return;
    let socket: WebSocket | null = null;
    let stopped = false;
    let attempt = 0;
    let timer = 0;

    const connect = () => {
      socket = new WebSocket(supportSocketUrl());
      socket.onopen = () => {
        socket?.send(JSON.stringify({ type: "auth", accessToken: tokenRef.current }));
      };
      socket.onmessage = (event) => {
        // Not reset on open: the server opens the socket first and closes it when the token is bad.
        attempt = 0;
        const data = typeof event.data === "string" ? event.data : "";
        if (data.includes("case.updated") || data.includes("message.created")) {
          const query = queryRef.current;
          if (query) void dispatch(loadCases(query));
          const id = openRef.current;
          if (id) void dispatch(loadCase(id));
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
