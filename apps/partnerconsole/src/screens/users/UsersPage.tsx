import { useEffect, useState } from "react";
import { EmptyState } from "@/components/molecules/EmptyState";
import { StatStrip } from "@/components/molecules/StatStrip/StatStrip";
import { PageActions } from "@/components/organisms/PageChrome/PageActions";

import { Box, Button, DataTable, LoadingState, Stack, Text, Toggle } from "@medmate/ui";

import { problemMessage } from "@/libs/utils/problemMessage";
import { saveServerCsv } from "@/libs/utils/csvUtils/csv";
import { usePageExport } from "@/components/organisms/PageChrome/PageChromeContext";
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
  usePageExport({
    run: () => saveServerCsv("users.csv", "/pharmacy/staff/export"),
  });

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
      <PageActions>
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
      </PageActions>
      <StatStrip
        items={[
          { label: "Team members", value: String(rows.length), hint: `${active} active` },
          { label: "Login enabled", value: String(withPin), hint: "with a PIN set" },
        ]}
      />
      {staff.status === "failed" ? (
        <Text className="mb-3 text-13 font-bold text-rose">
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
        <DataTable
          rows={rows}
          rowKey={(member) => member.id}
          onRowActivate={(member) => {
            setError(null);
            setRevealedPin(null);
            setEditing(member);
          }}
          columns={[
            {
              key: "member",
              header: "Member",
              cellClassName: "font-bold text-ink",
              render: (member) => member.displayName,
            },
            {
              key: "login",
              header: "Login",
              render: (member) => (
                <>
                  <Text className="text-ink-2">{displayPhone(member.phone)}</Text>
                  <Text className="text-xs text-muted">{member.pinSet ? "PIN set" : "No PIN"}</Text>
                </>
              ),
            },
            {
              key: "access",
              header: "Access",
              cellClassName: "text-ink-2",
              render: (member) => (
                <span title={`${accessLabel(member.permissions)} permissions enabled`}>
                  {accessShortLabel(member.permissions)}
                </span>
              ),
            },
            {
              key: "status",
              header: "Status",
              render: (member) => (
                <Toggle
                  checked={!member.disabled}
                  aria-label={`Status for ${member.displayName}`}
                  onChange={(active) => void setDisabled(member, !active)}
                />
              ),
            },
            {
              key: "actions",
              header: "Actions",
              align: "right",
              render: (member) => (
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
              ),
            },
          ]}
        />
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
