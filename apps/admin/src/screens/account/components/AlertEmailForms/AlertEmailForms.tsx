import { useState, type FormEvent } from "react";
import { Button, Field, Input, Text } from "@medmate/ui";
import { Notice } from "@/components/molecules/Notice";
import type { useAction } from "@/libs/hooks/useAction";
import type { AlertEmail } from "@/libs/types/account";
import { displayDateTime } from "@/libs/utils/dateUtils";
import { useAppDispatch } from "@/store";
import { confirmEmail, sendEmailCode } from "@/store/slices/account";
import { emailConfirmed } from "@/store/slices/auth";

export function AlertEmailForms({
  data: { email, waiting, proposed },
  action: { busy, error, run, clear },
}: {
  data: AlertEmail;
  action: ReturnType<typeof useAction>;
}) {
  const dispatch = useAppDispatch();
  const [address, setAddress] = useState(proposed ?? "");
  const [code, setCode] = useState("");
  const [another, setAnother] = useState(false);
  // The field that was pressed away is gone, so the keyboard goes on in the next one.
  const [moved, setMoved] = useState(false);
  const askCode = waiting && !another;

  function change(toAnother: boolean) {
    if (busy) return;
    clear();
    setMoved(true);
    setAnother(toAnother);
  }

  function send(to: string) {
    // Before the request: the code field appears as soon as the answer is stored.
    setMoved(true);
    void run(async () => {
      await dispatch(sendEmailCode(to)).unwrap();
      setAnother(false);
      setCode("");
    }, `A code was sent to ${to}.`);
  }

  function submit(event: FormEvent) {
    event.preventDefault();
    if (!askCode) return send(address.trim());
    void run(async () => {
      await dispatch(confirmEmail(code.trim())).unwrap();
      dispatch(emailConfirmed());
      setAddress("");
    }, "Your email address is confirmed.");
  }

  return (
    <div className="grid max-w-[480px] gap-4 text-[13.5px]">
      <Text className="font-medium break-words text-ink">{email ?? "No address yet"}</Text>
      {askCode ? (
        <Text className="break-words text-ink-2">
          Type the 6-digit code that was sent to <strong>{waiting.email}</strong>. It works until{" "}
          {displayDateTime(waiting.expiresAt)}.
          {email ? " Until then, alerts go to the old address." : ""}
        </Text>
      ) : null}
      <form className="grid gap-3" onSubmit={submit}>
        {askCode ? (
          <Field key="code" label="Code" htmlFor="alert-code" gap="tight">
            <Input
              id="alert-code"
              inputMode="numeric"
              autoComplete="one-time-code"
              maxLength={6}
              required
              autoFocus={moved}
              value={code}
              onChange={(event) => setCode(event.target.value)}
            />
          </Field>
        ) : (
          <Field
            key="address"
            label={email ? "New email address" : "Email address"}
            htmlFor="alert-email"
            gap="tight"
          >
            <Input
              id="alert-email"
              type="email"
              autoComplete="email"
              required
              autoFocus={moved}
              value={address}
              onChange={(event) => setAddress(event.target.value)}
            />
          </Field>
        )}
        {error ? <Notice tone="bad">{error}</Notice> : null}
        <div className="flex flex-wrap items-center gap-2">
          <Button type="submit" aria-disabled={busy} aria-busy={busy}>
            {askCode ? "Confirm address" : "Send code"}
          </Button>
          {askCode ? (
            <>
              <Button
                type="button"
                variant="line"
                aria-disabled={busy}
                onClick={() => send(waiting.email)}
              >
                Send a new code
              </Button>
              <Button
                type="button"
                variant="ghost"
                aria-disabled={busy}
                onClick={() => change(true)}
              >
                Use another address
              </Button>
            </>
          ) : waiting ? (
            <Button
              type="button"
              variant="ghost"
              aria-disabled={busy}
              onClick={() => change(false)}
            >
              Type the code for {waiting.email}
            </Button>
          ) : null}
        </div>
      </form>
    </div>
  );
}
