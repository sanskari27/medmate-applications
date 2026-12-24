import { useState } from "react";
import { Button, Text } from "@medmate/ui";
import { ActionDialog } from "@/components/molecules/ActionDialog";
import { Notice } from "@/components/molecules/Notice";
import { LeaveGuard } from "@/components/molecules/LeaveGuard";
import { Loaded } from "@/components/molecules/PageStates";
import { Section } from "@/components/molecules/Section";
import { useAction } from "@/libs/hooks/useAction";
import { useAsked } from "@/libs/hooks/useAsked";
import { useLoad } from "@/libs/hooks/useLoad";
import type { RecoveryStatus } from "@/libs/types/account";
import { displayDateTime } from "@/libs/utils/dateUtils";
import { accountService } from "@/services/account";
import { useAppDispatch, useAppSelector } from "@/store";
import { fetchRecoveryStatus, selectRecovery } from "@/store/slices/account";

function left({ left, createdAt }: RecoveryStatus) {
  if (!createdAt) return "You have no recovery codes yet.";
  return `${left} of 10 codes are left. They were created on ${displayDateTime(createdAt)}. If you do not have this list, create new codes.`;
}

export function RecoveryCodes() {
  const dispatch = useAppDispatch();
  const status = useAppSelector(selectRecovery);
  const reload = useLoad(() => dispatch(fetchRecoveryStatus()));
  // Only here, so that the codes are gone when the page is left.
  const [codes, setCodes] = useState<string[] | null>(null);
  const action = useAction(
    "The new codes did not arrive. The old codes may have stopped working already, so create new codes again.",
  );
  const copy = useAction();
  const { busy, error, run } = action;
  const { asked, ask, close, problem } = useAsked<true>(action, () => status.data?.createdAt);

  async function create() {
    const done = await run(async () => {
      try {
        setCodes((await accountService.createRecoveryCodes()).codes);
        // "Copied" was about the codes from before.
        copy.clear();
      } finally {
        // Also after a failure: the server can have made the codes, and the answer was lost.
        await dispatch(fetchRecoveryStatus());
      }
    });
    if (done) close();
  }

  return (
    <Section title="Recovery codes">
      <div className="grid gap-3 text-[13.5px] text-ink-2">
        <Text>A recovery code signs you in once, in place of the SMS code.</Text>
        {problem ? <Notice tone="bad">{problem}</Notice> : null}
        <Loaded
          state={status}
          loading="Loading your recovery codes"
          failed="Could not load your recovery codes"
          onRetry={reload}
        >
          {(data) => (
            <div className="grid justify-items-start gap-3">
              <Text className="font-medium text-ink">{left(data)}</Text>
              <Button type="button" variant="line" onClick={() => ask(true)}>
                Create new codes
              </Button>
            </div>
          )}
        </Loaded>
        {codes ? (
          <div className="grid justify-items-start gap-3">
            <Notice tone="warn">
              These codes are shown only now. Print them, or keep them in a password manager. Do not
              keep them on the phone that gets the SMS code.
            </Notice>
            <div className="print-area">
              <Text className="font-bold text-ink">MedMate admin recovery codes</Text>
              <ul className="mt-2 grid gap-1 font-mono text-[15px] text-ink">
                {codes.map((code) => (
                  <li key={code}>{code}</li>
                ))}
              </ul>
            </div>
            <div className="flex flex-wrap gap-2">
              <Button type="button" variant="line" onClick={() => window.print()}>
                Print
              </Button>
              <Button
                type="button"
                variant="line"
                onClick={() =>
                  void copy.run(() => navigator.clipboard.writeText(codes.join("\n")), "Copied")
                }
              >
                Copy
              </Button>
              <Button type="button" onClick={() => setCodes(null)}>
                I have stored them
              </Button>
            </div>
            <span role="status" className="text-[12.5px] text-muted">
              {copy.error ? "Select the codes to copy them." : copy.notice}
            </span>
          </div>
        ) : null}
      </div>
      <LeaveGuard
        dirty={codes !== null}
        title="Have you stored the codes?"
        body="They are shown only now, and the old codes do not work any more."
      />
      {asked ? (
        <ActionDialog
          title="Create new recovery codes?"
          confirm="Create new codes"
          busy={busy}
          error={error}
          onClose={close}
          onConfirm={() => void create()}
        >
          <p className="m-0">
            You get ten new codes. The old codes stop working. All admins get an email now, and
            again each time a code is used.
          </p>
        </ActionDialog>
      ) : null}
    </Section>
  );
}
