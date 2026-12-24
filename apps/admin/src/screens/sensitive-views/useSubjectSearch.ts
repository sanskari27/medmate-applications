import { useEffect, useRef, useState } from "react";
import { problemMessage } from "@/libs/utils/problemMessage";
import { isPhone } from "@/libs/utils/personSearch";
import { RequestError } from "@/services/api";
import { auditService } from "@/services/audit";

const ACCOUNT_IDS = /^[0-9a-f-]{36}(,[0-9a-f-]{36})*$/i;

/** A full phone number or account ids. Anything else is still being typed. */
export const isSubject = (text: string) => isPhone(text) || ACCOUNT_IDS.test(text);

type Failure = {
  text: string;
  error: string;
  /** The server looked and found nobody. Nothing is broken. */
  nobody: boolean;
};

/**
 * Searches by a phone number without writing it into the page address, where the browser history
 * would keep it. The address gets the account ids of the number instead.
 */
export function useSubjectSearch(subject: string, onFound: (accountIds: string) => void) {
  // What was typed for these ids. By ids, because the address changes a moment after the answer.
  const [typed, setTyped] = useState<Record<string, string>>({});
  const [failed, setFailed] = useState<Failure | null>(null);
  const [busy, setBusy] = useState(false);
  const found = useRef(onFound);
  found.current = onFound;
  // A late answer must not replace a newer search, or change the address of another page.
  const latest = useRef(0);
  useEffect(() => () => void (latest.current += 1), []);
  // A change that did not come from here, such as the menu entry of this page, leaves the failed
  // search behind. The own one must not: it can arrive after the next search has failed already.
  const own = useRef(subject);
  useEffect(() => {
    if (subject !== own.current) setFailed(null);
    own.current = subject;
  }, [subject]);

  function show(ids: string) {
    own.current = ids;
    setFailed(null);
    found.current(ids);
  }

  async function search(text: string) {
    latest.current += 1;
    const turn = latest.current;
    if (!text || ACCOUNT_IDS.test(text)) {
      setBusy(false);
      return show(text);
    }
    setBusy(true);
    try {
      const ids = (await auditService.subject(text)).accountIds.join(",");
      if (turn !== latest.current) return;
      setTyped((before) => ({ ...before, [ids]: text }));
      show(ids);
    } catch (failure) {
      if (turn === latest.current) {
        setFailed({
          text,
          error: problemMessage(failure, "Could not search this number"),
          nobody: failure instanceof RequestError && failure.status === 404,
        });
      }
    } finally {
      if (turn === latest.current) setBusy(false);
    }
  }

  return {
    value: typed[subject] ?? subject,
    failed,
    busy,
    search,
    forget: () => setFailed(null),
  };
}
