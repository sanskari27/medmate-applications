import { Link, useParams } from "react-router-dom";
import { Button } from "@medmate/ui";
import { Notice } from "@/components/molecules/Notice";
import { StatusPill } from "@/components/molecules/StatusPill";
import { LoadedRecord, RecordPage, StaffDialog, type StaffDraft } from "@/components/organisms";
import { useAction } from "@/libs/hooks/useAction";
import { useAsked } from "@/libs/hooks/useAsked";
import { useLoad } from "@/libs/hooks/useLoad";
import { useReloadAt } from "@/libs/hooks/useReloadAt";
import type { ApprovalReceipt } from "@/libs/types/approvals";
import { sentNotice } from "@/libs/utils/approvals/model";
import { codeLabel } from "@/libs/utils/codeLabel";
import { formatWhen } from "@/libs/utils/orders/model";
import {
  nameOf,
  registrationWarning,
  rolesOf,
  stateView,
  type PersonStep,
  type StaffPerson,
} from "@/libs/utils/users/model";
import { useAppDispatch, useAppSelector } from "@/store";
import { selectSession, useCan } from "@/store/slices/auth";
import { actOnPerson, fetchPerson, selectPerson } from "@/store/slices/users";
import { Overview } from "./components/Overview";
import { PersonDialog, type Ask } from "./components/PersonDialog";
import { RegistrationDialog, RegistrationSection } from "./components/Registration";

const BACK = { to: "/users", label: "Staff" };

export function UserDetailPage() {
  const { staffId = "" } = useParams();
  const dispatch = useAppDispatch();
  const detail = useAppSelector(selectPerson);
  const reload = useLoad(() => dispatch(fetchPerson(staffId)), staffId);
  useReloadAt(reload, detail.data?.person.suspendedUntil ?? detail.data?.suspendAgainAt);
  return (
    <LoadedRecord
      title="Person"
      back={BACK}
      state={detail}
      arg={staffId}
      loading="Loading person"
      // An admin that nobody approved yet has no account.
      failed="Could not open this person"
      onRetry={reload}
    >
      {(data) => <PersonRecord data={data} />}
    </LoadedRecord>
  );
}

/** A request about this admin that another admin must decide. Only an admin can open it. */
function WaitingRequest({ id, what, linked }: { id: string; what: string; linked: boolean }) {
  return (
    <Notice
      tone="info"
      action={
        linked ? (
          <Link to={`/approvals/${id}`} className="shrink-0 font-bold underline">
            Open the request
          </Link>
        ) : null
      }
    >
      A request to {what} this admin waits for another admin.
    </Notice>
  );
}

/** A request answers with a receipt, which has its own words. */
const DONE: Record<
  Exclude<PersonStep["kind"], "removal" | "enableRequest">,
  (name: string) => string
> = {
  change: () => "The changes are saved.",
  disable: (name) => `${name} is disabled.`,
  suspend: (name) => `${name} is suspended for 24 hours.`,
  lift: (name) => `The suspension of ${name} is ended.`,
  confirm: (name) => `${name} is removed.`,
  enable: (name) => `${name} is enabled.`,
  endSessions: (name) => `All sessions of ${name} are ended.`,
  registration: () => "The registration is saved.",
};

function PersonRecord({ data }: { data: StaffPerson }) {
  const { person, suspension, suspendAgainAt, removalId, enableId, work, devices, registration } =
    data;
  const me = useAppSelector(selectSession)!.account.id;
  const editor = useCan()("staff:act");
  const dispatch = useAppDispatch();
  const action = useAction("Could not save this change");
  const { busy, error, notice, run } = action;
  const { asked, ask, close, problem } = useAsked<Ask | "roles" | "registration">(action, () => [
    person.state,
    person.roles,
    removalId,
    enableId,
    suspension?.byId,
    work,
    devices,
    registration?.recordedAt,
  ]);
  const name = nameOf(person);
  const own = person.id === me;
  const admin = person.accountType === "admin";
  const disabled = person.state === "disabled";
  const suspended = person.state === "suspended";
  // Nobody has signed in yet, so one admin alone can take the account back.
  const unused = person.state === "invited";
  const suspendedByMe = suspended && suspension?.byId === me;
  const warning = registrationWarning(person.registration);

  function askSuspend() {
    // The dialog says when the suspension ends, and the page can be open since long ago.
    void dispatch(fetchPerson(person.id));
    ask("suspend");
  }

  async function act(step: PersonStep) {
    const done = await run(
      () => dispatch(actOnPerson({ id: person.id, step })).unwrap(),
      (answer) =>
        step.kind === "removal" || step.kind === "enableRequest"
          ? sentNotice(answer as ApprovalReceipt)
          : DONE[step.kind](name),
    );
    if (done) close();
  }

  function saveRoles({ displayName, subtypes, reason, rolesChanged }: StaffDraft) {
    void act({
      kind: "change",
      body: rolesChanged ? { displayName, subtypes, reason } : { displayName },
    });
  }

  function button(label: string, what: Ask | "roles", danger = false) {
    return (
      <Button
        key={what}
        type="button"
        variant={danger ? "rose" : "line"}
        onClick={() => (what === "suspend" ? askSuspend() : ask(what))}
      >
        {label}
      </Button>
    );
  }

  const actions = editor
    ? [
        !disabled && button(own ? "Change name" : "Change roles", "roles"),
        !own && disabled && !admin && button("Enable", "enable"),
        !own && disabled && admin && !enableId && button("Ask to enable", "enableRequest"),
        suspendedByMe && button("End the suspension", "lift"),
        !disabled && button("End all sessions", "endSessions"),
      ].filter(Boolean)
    : [];
  const danger =
    editor && !own && !disabled
      ? [
          (!admin || unused) && button("Disable", "disable", true),
          admin &&
            !unused &&
            !suspended &&
            !suspendAgainAt &&
            button("Suspend now", "suspend", true),
          admin && !unused && !removalId && button("Ask to remove", "removal", true),
          suspended && !suspendedByMe && button("Confirm the removal", "confirm", true),
        ].filter(Boolean)
      : [];

  return (
    <RecordPage
      title={name}
      back={BACK}
      status={<StatusPill {...stateView(person.state)} />}
      sub={rolesOf(person)}
      notice={notice}
      error={problem}
      warnings={
        <>
          {own && editor ? (
            <Notice tone="info">
              This is your own account. You cannot change your roles, suspend yourself or remove
              yourself. Another admin does that, and the last active admin always stays.
            </Notice>
          ) : null}
          {suspension && suspended ? (
            <Notice tone="warn">
              Suspended by {suspension.by ?? "an admin"} on {formatWhen(suspension.at)}. Access
              returns on {formatWhen(suspension.until)} unless a second person confirms
              {suspendedByMe ? ", or earlier when you end the suspension" : ""}. Reason:{" "}
              {[codeLabel(suspension.reason), suspension.note].filter(Boolean).join(": ")}
            </Notice>
          ) : null}
          {suspendAgainAt && !suspended && !disabled && editor ? (
            <Notice tone="info">
              You suspended this admin less than 7 days ago. You can do it again on{" "}
              {formatWhen(suspendAgainAt)}. Until then, ask for the removal, or ask another admin.
            </Notice>
          ) : null}
          {removalId ? <WaitingRequest id={removalId} what="remove" linked={editor} /> : null}
          {enableId ? <WaitingRequest id={enableId} what="enable" linked={editor} /> : null}
          {warning ? <Notice tone={warning.tone}>{warning.label}.</Notice> : null}
        </>
      }
      actions={actions.length ? actions : null}
      danger={danger.length ? danger : null}
      history={{ type: "staff", id: person.id }}
      tabs={[
        {
          id: "overview",
          label: "Overview",
          content: (
            <>
              <Overview data={data} />
              {person.roles.includes("pharmacist") ? (
                <RegistrationSection
                  key={person.id}
                  data={data}
                  onEdit={editor ? () => ask("registration") : undefined}
                />
              ) : null}
            </>
          ),
        },
      ]}
    >
      {asked === "roles" ? (
        <StaffDialog
          member={person}
          kind={own ? "own" : admin ? "admin" : "person"}
          saving={busy}
          error={error}
          onClose={close}
          onSave={saveRoles}
        />
      ) : null}
      {asked === "registration" ? (
        <RegistrationDialog
          stored={registration}
          saving={busy}
          error={error}
          onClose={close}
          onSave={(body) => void act({ kind: "registration", body })}
        />
      ) : null}
      {asked && asked !== "roles" && asked !== "registration" ? (
        <PersonDialog
          ask={asked}
          data={data}
          own={own}
          busy={busy}
          error={error}
          onStep={(step) => void act(step)}
          onClose={close}
        />
      ) : null}
    </RecordPage>
  );
}
