import { useEffect, useState } from "react";
import { EmptyState } from "@/components/molecules/EmptyState";

import { Box, Button, CardLine, FitText, LoadingState, Stack, Text, Toggle } from "@medmate/ui";

import { problemMessage } from "@/libs/utils/problemMessage";
import { useAppDispatch, useAppSelector } from "@/store/hooks";
import {
  createStaff,
  loadStaff,
  selectUsers,
  selectUsersSave,
  updateStaff,
} from "@/store/slices/users";
import { UserDialog } from "./components/UserDialog";
import { displayPhone } from "@/libs/utils/phoneUtils";
import {
  accessLabel,
  accessShortLabel,
  type StaffDraft,
  type StaffMember,
} from "@/libs/utils/usersUtils/catalog";

export function UsersPage() {
  const dispatch = useAppDispatch();
  const staff = useAppSelector(selectUsers);
  const saveState = useAppSelector(selectUsersSave);
  useEffect(() => {
    void dispatch(loadStaff());
  }, [dispatch]);
  const [editing, setEditing] = useState<StaffMember | "new" | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [revealedPin, setRevealedPin] = useState<string | null>(null);
  const rows = staff.data ?? [];
  const active = rows.filter((member) => !member.disabled).length;
  const withPin = rows.filter((member) => member.pinSet).length;

  function closeDialog() {
    setEditing(null);
    setError(null);
    setRevealedPin(null);
  }

  async function save(draft: StaffDraft) {
    setError(null);
    const member = editing !== "new" && editing ? editing : null;
    const result = member
      ? await dispatch(
          updateStaff({
            id: member.id,
            body: {
              displayName: draft.displayName,
              phone: draft.phone,
              permissions: draft.permissions,
              ...(draft.pin ? { pin: draft.pin } : {}),
            },
          }),
        )
      : await dispatch(createStaff(draft));
    if (result.meta.requestStatus === "rejected") {
      setError(problemMessage(result.payload, "Could not save this user"));
    } else if (draft.pin) {
      setRevealedPin(draft.pin);
    } else {
      closeDialog();
    }
  }

  async function setDisabled(member: StaffMember, disabled: boolean) {
    await dispatch(updateStaff({ id: member.id, body: { disabled } }));
  }

  return (
    <Box className="mx-auto max-w-[1680px]">
      <Box className="mb-[22px] grid min-w-0 grid-cols-[repeat(auto-fit,minmax(min(100%,168px),1fr))] gap-4">
        <StatCard label="Team members" value={String(rows.length)} hint={`${active} active`} />
        <StatCard label="Login enabled" value={String(withPin)} hint="with a PIN set" />
      </Box>
      <Stack direction="row" align="center" justify="end" className="mb-4 gap-2">
        <Button
          type="button"
          onClick={() => {
            setError(null);
            setRevealedPin(null);
            setEditing("new");
          }}
        >
          Add user
        </Button>
      </Stack>
      {staff.status === "failed" ? (
        <Text className="mb-3 text-[12.5px] font-bold text-rose">
          {problemMessage(staff.error, "Could not load staff")}
        </Text>
      ) : null}
      {staff.status === "loading" ? <LoadingState label="Loading staff" /> : null}
      {staff.status !== "loading" && staff.status !== "failed" && rows.length === 0 ? (
        <EmptyState
          title="No staff users yet"
          body="Add a user to grant counter or back-office access."
        />
      ) : null}
      {rows.length > 0 ? (
        <Box className="overflow-hidden rounded-md border border-line bg-paper shadow-sm">
          <Box className="overflow-x-auto">
            <table className="w-full border-separate border-spacing-0 text-[13px]">
              <thead>
                <tr>
                  {["Member", "Login", "Access", "Status", "Actions"].map((label) => (
                    <th
                      key={label}
                      className={`sticky top-0 z-[1] border-b border-line bg-wash-2 px-3.5 py-[11px] text-[10.5px] font-bold tracking-[0.07em] text-muted uppercase ${label === "Actions" ? "text-right" : "text-left"}`}
                    >
                      {label}
                    </th>
                  ))}
                </tr>
              </thead>
              <tbody>
                {rows.map((member) => (
                  <tr key={member.id} className="border-t border-line">
                    <td className="px-3.5 py-3 font-bold text-ink">{member.displayName}</td>
                    <td className="px-3.5 py-3">
                      <Text className="text-ink-2">{displayPhone(member.phone)}</Text>
                      <Text className="text-[11px] text-muted">
                        {member.pinSet ? "PIN set" : "No PIN"}
                      </Text>
                    </td>
                    <td className="px-3.5 py-3 text-ink-2">
                      <span title={`${accessLabel(member.permissions)} permissions enabled`}>
                        {accessShortLabel(member.permissions)}
                      </span>
                    </td>
                    <td className="px-3.5 py-3">
                      <Toggle
                        checked={!member.disabled}
                        aria-label={`Status for ${member.displayName}`}
                        onChange={(active) => void setDisabled(member, !active)}
                      />
                    </td>
                    <td className="px-3.5 py-3">
                      <Stack direction="row" className="justify-end gap-1">
                        <Button
                          type="button"
                          variant="ghost"
                          size="sm"
                          aria-label={`Edit ${member.displayName}`}
                          onClick={() => {
                            setError(null);
                            setRevealedPin(null);
                            setEditing(member);
                          }}
                        >
                          Edit
                        </Button>
                      </Stack>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </Box>
        </Box>
      ) : null}
      {editing ? (
        <UserDialog
          member={editing === "new" ? null : editing}
          saving={saveState.status === "loading"}
          error={error}
          revealedPin={revealedPin}
          onClose={closeDialog}
          onSave={(draft) => void save(draft)}
        />
      ) : null}
    </Box>
  );
}

function StatCard({ label, value, hint }: { label: string; value: string; hint: string }) {
  return (
    <Box className="min-w-0 max-w-full overflow-hidden rounded-md border border-line bg-paper p-4 shadow-sm">
      <CardLine className="text-[11px] font-bold tracking-[0.08em] text-muted uppercase">
        {label}
      </CardLine>
      <FitText className="mt-1 font-display text-[26px] font-extrabold text-ink">{value}</FitText>
      <CardLine className="text-[12px] text-muted">{hint}</CardLine>
    </Box>
  );
}
