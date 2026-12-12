/** Write one digit, or a pasted run, into a fixed-length code. */
export function placeDigits(
  current: string,
  length: number,
  index: number,
  raw: string,
): { value: string; focus: number } {
  const incoming = raw.replace(/\D/g, "");
  if (incoming.length > 1) {
    const value = incoming.slice(0, length);
    return { value, focus: Math.max(0, Math.min(value.length, length) - 1) };
  }
  const chars = Array.from({ length }, (_, place) => current[place] ?? "");
  chars[index] = incoming;
  const value = chars.join("").replace(/\D/g, "").slice(0, length);
  const focus = incoming && index < length - 1 ? index + 1 : index;
  return { value, focus };
}
