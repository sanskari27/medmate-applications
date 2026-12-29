import { afterEach, describe, expect, it, vi } from "vitest";
import { playChatTone } from "./playChatTone";

afterEach(() => {
  vi.unstubAllGlobals();
});

describe("playChatTone", () => {
  it("does nothing when the browser has no audio", () => {
    vi.stubGlobal("AudioContext", undefined);
    playChatTone();
  });

  it("plays a short tone", async () => {
    const stop = vi.fn();
    const start = vi.fn();
    const close = vi.fn();
    class Fake {
      currentTime = 0;
      destination = {};
      createOscillator() {
        const oscillator = {
          frequency: { value: 0 },
          connect: vi.fn(),
          start,
          stop,
          onended: null as null | (() => void),
        };
        queueMicrotask(() => oscillator.onended?.());
        return oscillator;
      }
      createGain() {
        return { gain: { value: 0 }, connect: vi.fn() };
      }
      close = close;
    }
    vi.stubGlobal("AudioContext", Fake);
    playChatTone();
    expect(start).toHaveBeenCalled();
    expect(stop).toHaveBeenCalled();
    await Promise.resolve();
    expect(close).toHaveBeenCalled();
  });

  it("uses webkitAudioContext and ignores a refused start", () => {
    vi.stubGlobal("AudioContext", undefined);
    vi.stubGlobal(
      "webkitAudioContext",
      class {
        constructor() {
          throw new Error("blocked");
        }
      },
    );
    playChatTone();
  });
});
