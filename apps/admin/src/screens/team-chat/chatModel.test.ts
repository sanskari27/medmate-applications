import { describe, expect, it } from "vitest";
import type { TeamChatMessage, TeamChatThread } from "@/services/team-chat";
import {
  aroundMatch,
  chatRows,
  dayLabel,
  initials,
  listTime,
  otherPerson,
  sizeLabel,
} from "./chatModel";

const now = Date.parse("2026-12-29T19:00:00Z"); // 00:30 on 30 December in India

describe("chatModel", () => {
  it("takes the first and the last name for the initials", () => {
    expect(initials("Nia")).toBe("N");
    expect(initials(" ada maria fernandes ")).toBe("AF");
    expect(initials("")).toBe("");
  });

  it("names days as they are in India", () => {
    expect(dayLabel("2026-12-29T18:40:00Z", now)).toBe("Today");
    expect(dayLabel("2026-12-29T18:20:00Z", now)).toBe("Yesterday");
    expect(dayLabel("2026-12-24T10:00:00Z", now)).toBe("24 Dec 2026");
    expect(listTime("2026-12-29T18:40:00Z", now)).toBe("00:10");
    expect(listTime("2026-12-29T18:20:00Z", now)).toBe("Yesterday");
    expect(listTime(null)).toBe("");
  });

  it("writes a file size", () => {
    expect(sizeLabel(9)).toBe("1 KB");
    expect(sizeLabel(88_000)).toBe("86 KB");
    expect(sizeLabel(1_840_000)).toBe("1.8 MB");
  });

  it("puts messages of one person together, but not over five minutes or a day", () => {
    const at = (authorId: string, createdAt: string) =>
      ({ authorId, createdAt }) as TeamChatMessage;
    const rows = chatRows([
      at("a", "2026-12-20T10:00:00Z"),
      at("a", "2026-12-20T10:04:00Z"),
      at("a", "2026-12-20T10:10:00Z"),
      at("b", "2026-12-20T10:11:00Z"),
      at("b", "2026-12-21T10:11:00Z"),
    ]);
    expect(rows.map((row) => row.first)).toEqual([true, false, true, true, true]);
    expect(rows.map((row) => row.day)).toEqual(["20 Dec 2026", null, null, null, "21 Dec 2026"]);
  });

  it("cuts a long message around the match", () => {
    expect(aroundMatch("The payout", "PAY")).toEqual(["The ", "pay", "out"]);
    expect(aroundMatch(`${"a".repeat(40)}pay`, "pay")).toEqual([`…${"a".repeat(24)}`, "pay", ""]);
    expect(aroundMatch("file.pdf", "x%")).toEqual(["file.pdf", "", ""]);
  });

  it("finds the other person of a direct chat", () => {
    const members = [
      { id: "me", displayName: "Ada", roleLabel: "" },
      { id: "nia", displayName: "Nia", roleLabel: "" },
    ];
    expect(otherPerson({ kind: "direct", members } as TeamChatThread, "me")?.id).toBe("nia");
    expect(otherPerson({ kind: "group", members } as TeamChatThread, "me")).toBeUndefined();
  });
});
