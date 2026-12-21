let context: AudioContext | null = null;
let unlocked = false;
let ringTimer = 0;
let ringStop = 0;

function audio(): AudioContext | null {
  const Ctor =
    typeof AudioContext !== "undefined"
      ? AudioContext
      : (window as unknown as { webkitAudioContext?: typeof AudioContext }).webkitAudioContext;
  if (!Ctor) return null;
  if (!context) context = new Ctor();
  return context;
}

export function unlockNoticeSound() {
  const ctx = audio();
  if (!ctx) return;
  unlocked = true;
  if (ctx.state === "suspended") void ctx.resume();
}

export function noticeSoundReady() {
  return unlocked;
}

function tone(frequency: number, duration: number, start: number, gainValue: number) {
  const ctx = audio();
  if (!ctx || !unlocked) return;
  const oscillator = ctx.createOscillator();
  const gain = ctx.createGain();
  oscillator.type = "sine";
  oscillator.frequency.value = frequency;
  gain.gain.value = gainValue;
  oscillator.connect(gain);
  gain.connect(ctx.destination);
  oscillator.start(ctx.currentTime + start);
  oscillator.stop(ctx.currentTime + start + duration);
}

export function playChime() {
  tone(880, 0.12, 0, 0.08);
  tone(1174, 0.16, 0.1, 0.07);
}

export function stopOrderRing() {
  window.clearInterval(ringTimer);
  window.clearTimeout(ringStop);
  ringTimer = 0;
  ringStop = 0;
}

export function playOrderRing() {
  stopOrderRing();
  if (!unlocked) return;
  const ring = () => {
    // Two tones at 0.5 peak at 1.0 together.
    tone(440, 1.2, 0, 0.5);
    tone(480, 1.2, 0, 0.5);
  };
  ring();
  ringTimer = window.setInterval(ring, 2000);
  ringStop = window.setTimeout(stopOrderRing, 15_000);
}

export function resetNoticeSound() {
  stopOrderRing();
  unlocked = false;
  context = null;
}
