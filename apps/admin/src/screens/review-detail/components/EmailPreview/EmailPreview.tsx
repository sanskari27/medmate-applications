import { useEffect, useState } from "react";
import { Text } from "@medmate/ui";
import { Notice } from "@/components/molecules/Notice";
import { TryAgain } from "@/components/molecules/PageStates";
import { usePageLoad } from "@/libs/hooks/usePageLoad";
import { argKey } from "@/libs/types/asyncState";
import type { DecisionBody } from "@/libs/types/reviews";
import { cn } from "@/libs/utils/className";
import { reviewsService } from "@/services/reviews";

const TYPING_PAUSE = 400;

/** The email that leaves after this decision, as the server writes it. It never blocks the decision. */
export function EmailPreview({ id, body }: { id: string; body: DecisionBody }) {
  const comment = body.decision === "reject" ? body.comment : null;
  const [asked, setAsked] = useState(comment);

  useEffect(() => {
    const timer = window.setTimeout(() => setAsked(comment), TYPING_PAUSE);
    return () => window.clearTimeout(timer);
  }, [comment]);

  const arg =
    asked === ""
      ? null
      : { id, body: asked === null ? body : { decision: "reject" as const, comment: asked } };
  // Not from the store: at the next stage of the same pharmacy the same question has another answer.
  const { state, reload } = usePageLoad(
    ({ id, body }) => reviewsService.previewDecision(id, body),
    arg,
    "The server did not answer.",
  );
  const mine = arg !== null && state.asked === argKey(arg);
  const shown = mine && state.status === "succeeded" ? state.data : null;

  function content() {
    if (comment === "")
      return <Text className="text-muted">Write the comment to see the email.</Text>;
    if (shown) {
      const { email } = shown;
      if (!email) return <Text className="text-muted">No email goes out at this step.</Text>;
      return (
        // Dimmed while the typed comment is newer than the text that is shown.
        <div aria-busy={comment !== asked} className={cn(comment !== asked && "opacity-55")}>
          {email.to === null ? (
            <Notice tone="warn">
              This pharmacy has no email address, so nobody gets this email. Call the owner.
            </Notice>
          ) : (
            <Text className="break-words text-muted">To: {email.to}</Text>
          )}
          <Text className="mt-2 font-semibold break-words text-ink">{email.subject}</Text>
          <Text className="mt-1 break-words whitespace-pre-wrap text-ink-2">{email.body}</Text>
        </div>
      );
    }
    if (mine && state.error) {
      return (
        <Notice tone="bad" action={<TryAgain onRetry={reload} busy={state.status === "loading"} />}>
          The email preview could not load. {state.error} You can still decide.
        </Notice>
      );
    }
    return null;
  }

  const waits = comment !== "" && !shown && !(mine && state.error);
  return (
    <section
      aria-label="The pharmacy gets this email"
      className="grid gap-1.5 border-t border-line pt-3 text-[13.5px]"
    >
      <Text className="text-xs font-bold text-ink-2">The pharmacy gets this email</Text>
      {/* Says that a new text is there, without reading it all again after each change. */}
      <div role="status">
        {waits ? <Text className="text-muted">Loading the email</Text> : null}
        {shown && comment === asked ? <span className="sr-only">The preview is ready</span> : null}
      </div>
      {content()}
    </section>
  );
}
