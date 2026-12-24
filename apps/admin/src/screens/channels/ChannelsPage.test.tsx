import { cleanup, fireEvent, screen, within } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { json, openPage, serve } from "../../../test-page";
import { ChannelsPage } from "./ChannelsPage";

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

const none = { sent: 0, failed: 0, failedPercent: null };
const quiet = {
  state: "no_messages",
  last15: none,
  last24: none,
  waiting: 0,
  stuck: 0,
  oldestWaitingAt: null,
  lastSuccessAt: null,
  failingSince: null,
};

async function rows(list: unknown[]) {
  serve(() => json(list));
  openPage("/channels", { "/channels": <ChannelsPage /> }, "support");
  await screen.findByRole("table");
  return (name: string) =>
    within(screen.getByRole("link", { name: `Failed ${name} messages` }).closest("tr")!);
}

describe("ChannelsPage", () => {
  it("shows the state of each channel in words, with the counts", async () => {
    const row = await rows([
      {
        ...quiet,
        channel: "sms",
        state: "fails",
        last15: { sent: 3, failed: 1, failedPercent: 25 },
        waiting: 2,
        lastSuccessAt: "2026-12-24T04:30:00Z",
        failingSince: "2026-12-24T04:40:00Z",
      },
      { ...quiet, channel: "email", state: "works", lastSuccessAt: "2026-12-24T04:30:00Z" },
      { ...quiet, channel: "push" },
    ]);
    expect(row("SMS").getByText("Fails")).toBeTruthy();
    expect(row("SMS").getByText("Since 24 Dec 2026, 10:10 am")).toBeTruthy();
    expect(row("SMS").getByText("3 sent")).toBeTruthy();
    expect(row("SMS").getByText("1 failed (25%)")).toBeTruthy();
    expect(row("SMS").getByText("24 Dec 2026,")).toBeTruthy();
    expect(row("SMS").getByText("10:00 am")).toBeTruthy();
    expect(row("Email").getByText("Works")).toBeTruthy();
    expect(row("Push").getByText("No messages yet")).toBeTruthy();
    expect(screen.getByRole("link", { name: "Failed SMS messages" }).getAttribute("href")).toBe(
      "/messages?channel=sms&state=failed",
    );
    expect(screen.getByRole("heading", { name: "When SMS is down" })).toBeTruthy();
  });

  it("says what it means when a channel is not set up", async () => {
    const row = await rows(
      ["sms", "email", "push"].map((channel) => ({ ...quiet, channel, state: "not_set_up" })),
    );
    expect(row("SMS").getByText("Nobody can sign in with a code")).toBeTruthy();
    expect(row("Email").getByText("Emails wait up to 24 hours and then fail")).toBeTruthy();
    expect(row("Push").getByText("The apps get no push messages")).toBeTruthy();
  });

  // Review C1: the server decides, and the page shows its word even next to good figures.
  it("never calls a failing channel working", async () => {
    const day = { sent: 90, failed: 5, failedPercent: 5 };
    const row = await rows([
      { ...quiet, channel: "sms", state: "some_fail", last24: day },
      {
        ...quiet,
        channel: "email",
        state: "fails",
        last24: day,
        waiting: 3,
        stuck: 2,
        oldestWaitingAt: "2026-12-24T04:30:00Z",
        lastSuccessAt: "2026-12-24T04:00:00Z",
      },
      {
        ...quiet,
        channel: "push",
        state: "fails",
        stuck: 1,
        oldestWaitingAt: "2026-12-24T04:30:00Z",
      },
    ]);
    expect(row("SMS").getByText("Some fail")).toBeTruthy();
    expect(row("Email").getByText("Fails")).toBeTruthy();
    expect(
      row("Email").getByText(
        "2 emails could not be sent yet, the oldest since 24 Dec 2026, 10:00 am. The system tries again.",
      ),
    ).toBeTruthy();
    expect(row("Push").getByText(/^1 email could not/)).toBeTruthy();
    expect(screen.queryByText("Works")).toBeNull();
  });

  it("says how old the figures are and loads them again", async () => {
    const calls = serve(() => json([{ ...quiet, channel: "sms" }]));
    openPage("/channels", { "/channels": <ChannelsPage /> }, "support");
    expect(await screen.findByText(/^Updated \d\d:\d\d IST$/)).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Refresh" }));
    await vi.waitFor(() => expect(calls).toHaveLength(2));
  });
});
