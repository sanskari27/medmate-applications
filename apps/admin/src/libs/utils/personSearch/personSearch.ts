const PHONE = /^(\+91)?[6-9]\d{9}$/;
const EMAIL = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

/** A full Indian mobile number, as the server takes it. */
export const isPhone = (text: string) => PHONE.test(text.replace(/ /g, ""));

/** A full phone number or a full email address. */
export const isPerson = (text: string) => isPhone(text) || EMAIL.test(text);

const IDS = /^[0-9a-f-]{36}(,[0-9a-f-]{36})*$/i;

/**
 * For every search text that goes into the page address, where a phone number or an email address
 * must not be. Separators do not hide a number: 98000.11122, (98000) 11122.
 */
export function personalProblem(text: string): string | null {
  if (IDS.test(text)) return null;
  return text.includes("@") || !/\p{L}/u.test(text) || text.replace(/\D/g, "").length >= 10
    ? "A phone number or an email address cannot be searched here."
    : null;
}
