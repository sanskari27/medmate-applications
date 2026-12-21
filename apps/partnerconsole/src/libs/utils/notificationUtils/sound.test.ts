import { afterEach, describe, expect, it, vi } from "vitest";
import {
  noticeSoundReady,
  playChime,
  playOrderRing,
  resetNoticeSound,
  stopOrderRing,
  unlockNoticeSound,
} from "./sound";

const played: { frequency: number; gain: number }[] = [];

class FakeAudio {
  state = "suspended";
  currentTime = 0;
  destination = {};
  resume = vi.fn(async () => {
    this.state = "running";
  });
  createOscillator() {
    const oscillator = {
      type: "",
      frequency: { value: 0 },
      connect(gain: { gain: { value: number } }) {
        played.push({ frequency: oscillator.frequency.value, gain: gain.gain.value });
      },
      start() {},
      stop() {},
    };
    return oscillator;
  }
  createGain() {
    return { gain: { value: 0 }, connect() {} };
  }
}

afterEach(() => {
  resetNoticeSound();
  played.length = 0;
  vi.unstubAllGlobals();
  vi.useRealTimers();
});

describe("notice sound", () => {
  it("stays silent until a gesture, then plays a chime and a ring", () => {
    vi.stubGlobal("AudioContext", FakeAudio);
    playChime();
    playOrderRing();
    expect(noticeSoundReady()).toBe(false);

    unlockNoticeSound();
    expect(noticeSoundReady()).toBe(true);
    playChime();
    vi.useFakeTimers();
    playOrderRing();
    expect(played.slice(-2)).toEqual([
      { frequency: 440, gain: 0.5 },
      { frequency: 480, gain: 0.5 },
    ]);
    vi.advanceTimersByTime(15_000);
    stopOrderRing();
  });

  it("uses webkit audio and skips sound when the api is missing", () => {
    vi.stubGlobal("AudioContext", undefined);
    vi.stubGlobal("webkitAudioContext", FakeAudio);
    unlockNoticeSound();
    playChime();

    resetNoticeSound();
    vi.stubGlobal("AudioContext", undefined);
    vi.stubGlobal("webkitAudioContext", undefined);
    unlockNoticeSound();
    playChime();
    expect(noticeSoundReady()).toBe(false);
  });

  it("does not resume a running context", () => {
    class Running extends FakeAudio {
      state = "running";
    }
    vi.stubGlobal("AudioContext", Running);
    unlockNoticeSound();
    unlockNoticeSound();
    playChime();
  });
});
