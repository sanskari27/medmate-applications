/** Writes a stored code such as "sole_owner" as words. Text that a person typed stays as it is. */
export function codeLabel(value: string): string {
  if (!/^[a-z]+([_-][a-z]+)*$/.test(value)) return value;
  const words = value.replace(/[_-]/g, " ");
  return words.charAt(0).toUpperCase() + words.slice(1);
}

/** The reason in the words of the server, with the note. An older record has only a text. */
export function codedReason(row: { reasonLabel: string | null; reason: string | null }): string {
  return [row.reasonLabel, row.reason].filter(Boolean).join(": ");
}
