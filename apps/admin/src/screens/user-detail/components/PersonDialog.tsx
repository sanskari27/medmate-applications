import { ActionDialog } from "@/components/molecules/ActionDialog";
import { ReasonDialog } from "@/components/molecules/ReasonDialog";
import { formatWhen } from "@/libs/utils/orders/model";
import { nameOf, type PersonStep, type StaffPerson } from "@/libs/utils/users/model";

export type Ask =
  | "disable"
  | "removal"
  | "suspend"
  | "confirm"
  | "lift"
  | "enable"
  | "enableRequest"
  | "endSessions";

/** How a disabled admin comes back. */
const UNDO =
  "To undo it, somebody asks to enable the account, and another admin agrees. When only one active admin is left, it happens after 24 hours.";

const TEXTS: Record<Ask, { title: (name: string) => string; confirm: string }> = {
  disable: { title: (name) => `Disable ${name}?`, confirm: "Disable account" },
  removal: { title: (name) => `Ask to remove ${name}?`, confirm: "Ask to remove" },
  suspend: { title: (name) => `Suspend ${name} now?`, confirm: "Suspend now" },
  confirm: {
    title: (name) => `Confirm the removal of ${name}?`,
    confirm: "Confirm the removal",
  },
  lift: { title: (name) => `End the suspension of ${name}?`, confirm: "End the suspension" },
  enable: { title: (name) => `Enable ${name}?`, confirm: "Enable account" },
  enableRequest: { title: (name) => `Ask to enable ${name}?`, confirm: "Ask to enable" },
  endSessions: { title: (name) => `End all sessions of ${name}?`, confirm: "End all sessions" },
};

function signedOut(devices: number) {
  if (devices === 0) return "No device is signed in now.";
  return devices === 1 ? "1 device is signed out now." : `${devices} devices are signed out now.`;
}

/** What the step does, how long it lasts, and how it can be undone. */
function effects(ask: Ask, data: StaffPerson, own: boolean) {
  const { person, devices, suspendUntil } = data;
  // Only while the page has the button.
  const canSuspend = person.state === "active" && !data.suspendAgainAt;
  const name = nameOf(person);
  const admin = person.accountType === "admin";
  switch (ask) {
    case "disable":
      return admin
        ? [
            `${name} never signed in, so you can do this alone, for example after a wrong mobile number. All admins get an email.`,
            UNDO,
          ]
        : [`${name} is signed out and cannot sign in until the account is enabled again.`];
    case "removal":
      return [
        `Another admin must agree before ${name} is removed. Nothing changes until then.`,
        "Then the account is disabled, all sessions end, the recovery codes are deleted, and open support cases go back to the queue.",
        `When you and ${name} are the only admins, ${name} is the one who must agree.${canSuspend ? ' If it cannot wait, use "Suspend now".' : ""}`,
        UNDO,
      ];
    case "suspend":
      return [
        `${name} is signed out at once. All admins get an email.`,
        `Access returns by itself after 24 hours, on ${formatWhen(suspendUntil)}. You can end the suspension earlier on this page.`,
        "Another admin can confirm the suspension. Then the account is disabled, and access does not return. When there is no other admin, the person who controls the server can confirm it.",
        `You cannot suspend ${name} again for 7 days, also when you end the suspension earlier.`,
      ];
    case "confirm":
      return [
        `${name} stays signed out. The account is disabled, the recovery codes are deleted, and open support cases go back to the queue.`,
        UNDO,
      ];
    case "lift":
      return [
        `${name} can sign in again at once. The sessions from before stay ended. All admins get an email.`,
        `You cannot suspend ${name} again until 7 days after you did it.`,
      ];
    case "enable":
      return [`${name} can sign in again, with the same roles. Old sessions stay ended.`];
    case "enableRequest":
      return [
        `Another admin must agree before ${name} can sign in again. If you are the only active admin, it happens after 24 hours.`,
        `Then ${name} has every right of an admin again. Old sessions stay ended, and there are no recovery codes, so ${name} must create new ones.`,
      ];
    case "endSessions":
      if (own) {
        return [
          `${signedOut(devices.length)} This also signs you out here.`,
          "Your recovery codes keep working.",
        ];
      }
      return [
        `${signedOut(devices.length)} ${name} must sign in again.`,
        ...(admin
          ? [
              `The recovery codes of ${name} are deleted too, because somebody else can have them. Tell ${name} to create new ones on the page Your account.`,
              `All admins get an email. You can do this twice within 24 hours.${canSuspend ? ' If somebody else uses the account, use "Suspend now".' : ""}`,
            ]
          : []),
      ];
  }
}

/** Says what one step does to this person, and asks for its reason. */
export function PersonDialog({
  ask,
  data,
  own,
  busy,
  error,
  onStep,
  onClose,
}: {
  ask: Ask;
  data: StaffPerson;
  own: boolean;
  busy: boolean;
  error: string | null;
  onStep: (step: PersonStep) => void;
  onClose: () => void;
}) {
  const { person, work } = data;
  const shared = {
    title: TEXTS[ask].title(nameOf(person)),
    confirm: TEXTS[ask].confirm,
    busy,
    error,
    onClose,
  };
  const lines = effects(ask, data, own).map((line) => (
    <p key={line} className="m-0">
      {line}
    </p>
  ));

  if (ask === "disable" || ask === "removal" || ask === "suspend") {
    return (
      <ReasonDialog
        area="staff_removal"
        tone="danger"
        {...shared}
        onConfirm={(reason) => onStep({ kind: ask, reason })}
      >
        {lines}
        {ask === "disable" && person.accountType !== "admin" ? (
          <>
            {work.cases.length ? (
              <div>
                These support cases go back to the queue:
                <ul>
                  {work.cases.map((item) => (
                    <li key={item.id}>
                      {item.ticket} {item.subject}
                    </li>
                  ))}
                </ul>
              </div>
            ) : null}
            {work.sheets.length ? (
              <div>
                These opening stock sheets move to you:
                <ul>
                  {work.sheets.map((sheet) => (
                    <li key={sheet.id}>{sheet.name}</li>
                  ))}
                </ul>
              </div>
            ) : null}
            {work.cases.length + work.sheets.length === 0 ? (
              <p className="m-0">No support case or sheet is assigned to them.</p>
            ) : null}
          </>
        ) : null}
      </ReasonDialog>
    );
  }

  if (ask === "confirm") {
    return (
      <ActionDialog tone="danger" {...shared} onConfirm={() => onStep({ kind: "confirm" })}>
        {lines}
      </ActionDialog>
    );
  }

  return (
    <ActionDialog
      reason={{ limit: 500 }}
      {...shared}
      onConfirm={(reason) => onStep({ kind: ask, reason })}
    >
      {lines}
    </ActionDialog>
  );
}
