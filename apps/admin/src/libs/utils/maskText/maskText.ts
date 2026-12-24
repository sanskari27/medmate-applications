/**
 * Keeps the last 4 characters of a bank or identity number. A short value is hidden whole.
 * A value that the server masked stays as it is, for example the UPI id "ra•••@okaxis".
 */
export function maskText(value: string | null | undefined): string | null {
  const text = value?.trim();
  if (!text) return null;
  if (text.includes("•")) return text;
  return text.length > 4 ? `•••• ${text.slice(-4)}` : "••••";
}
