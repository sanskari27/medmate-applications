import { useState } from "react";
import { Button, Field, Heading, Input, PhoneInput, Stack, Text } from "@medmate/ui";
import { Notice } from "@/components/molecules/Notice";
import { useAction } from "@/libs/hooks/useAction";
import { authService } from "@/services/auth";
import { useAppDispatch } from "@/store/hooks";
import { sessionStarted } from "@/store/slices/auth";

/**
 * Signs in with a recovery code. The code stays in this page: it goes straight to the server, and
 * only the session that comes back reaches the store.
 */
export function RecoveryPhase({ phone: given, onBack }: { phone: string; onBack: () => void }) {
  const dispatch = useAppDispatch();
  const [phone, setPhone] = useState(given);
  const [code, setCode] = useState("");
  const { busy, error, run, clear } = useAction("Could not sign in");
  const ready = /^[0-9]{10}$/.test(phone) && code.trim() !== "";

  function signIn() {
    if (!ready) return;
    void run(async () => {
      const session = await authService.recovery({ phone, code: code.trim() });
      dispatch(sessionStarted({ session, pinReset: false }));
    });
  }

  return (
    <Stack className="gap-0">
      <Heading level={2} className="text-[24px]">
        Use a recovery code
      </Heading>
      <Text className="mt-1.5 mb-[22px] text-[13.5px] text-muted">
        Type your mobile number and one of your recovery codes. Each code works once. Only admins
        have recovery codes. Without one, ask an admin for help.
      </Text>
      <Field label="Mobile number">
        <PhoneInput
          value={phone}
          onChange={(digits) => {
            setPhone(digits);
            clear();
          }}
          autoFocus
        />
      </Field>
      <Field label="Recovery code" htmlFor="recovery-code" className="mt-3">
        <Input
          id="recovery-code"
          className="font-mono"
          autoComplete="off"
          spellCheck={false}
          maxLength={20}
          value={code}
          onChange={(event) => {
            setCode(event.target.value.toUpperCase());
            clear();
          }}
          onKeyDown={(event) => {
            if (event.key === "Enter") signIn();
          }}
        />
      </Field>
      {error ? (
        <div className="mt-3">
          <Notice tone="bad">{error}</Notice>
        </div>
      ) : null}
      <Button
        size="lg"
        block
        className="mt-[22px]"
        disabled={!ready}
        aria-busy={busy}
        onClick={signIn}
      >
        Sign in
      </Button>
      <Button
        variant="link"
        className="mt-3.5 block w-full px-1.5 py-1.5 text-center text-[13px]"
        onClick={onBack}
      >
        ← Back to the SMS code
      </Button>
    </Stack>
  );
}
