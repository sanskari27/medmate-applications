import { useEffect, useRef } from "react";
import { useSelector } from "react-redux";
import { teamChatSocketUrl, type TeamChatEvent } from "@/services/team-chat";
import { selectAuth } from "@/store/slices/auth/authSelectors";

function parse(data: unknown): TeamChatEvent | null {
  if (typeof data !== "string" || !data) return null;
  try {
    const value = JSON.parse(data) as TeamChatEvent;
    return value && typeof value.type === "string" ? value : null;
  } catch {
    return null;
  }
}

/** Calls `onEvent` when Team Chat changes on the server. */
export function useTeamChatStream(onEvent: (event: TeamChatEvent) => void) {
  const token = useSelector(selectAuth).session?.accessToken;
  const tokenRef = useRef(token);
  const eventRef = useRef(onEvent);
  tokenRef.current = token;
  eventRef.current = onEvent;

  useEffect(() => {
    if (!token || typeof WebSocket === "undefined") return;
    let socket: WebSocket | null = null;
    let stopped = false;
    let attempt = 0;
    let timer = 0;

    const connect = () => {
      if (stopped) return;
      socket = new WebSocket(teamChatSocketUrl());
      socket.onopen = () => {
        attempt = 0;
        socket?.send(JSON.stringify({ type: "auth", accessToken: tokenRef.current }));
      };
      socket.onmessage = (event) => {
        const parsed = parse(event.data);
        if (parsed) eventRef.current(parsed);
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
