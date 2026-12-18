import { cn } from "../cn";

/** Rose border plus a replayable shake. Pass a rising tick so a second refuse animates again. */
export function amountShakeClass(shakeOnError?: boolean | number): string | undefined {
  if (shakeOnError !== true && !(typeof shakeOnError === "number" && shakeOnError !== 0)) {
    return undefined;
  }
  const tick = shakeOnError === true ? 1 : shakeOnError;
  return cn(
    "border-rose shadow-[0_0_0_3px_rgba(220,38,38,0.15)] focus:border-rose focus:shadow-[0_0_0_3px_rgba(220,38,38,0.15)]",
    tick % 2 === 0 ? "pd-shake-even" : "pd-shake-odd",
  );
}
