import { useState } from "react";
import { useNavigate } from "react-router-dom";
import { Button, type DataTableColumn, Text } from "@medmate/ui";
import { FilterSelect } from "@/components/molecules/Filters";
import { RecordLink } from "@/components/molecules/RecordLink";
import { StatusPill } from "@/components/molecules/StatusPill";
import { ListTable, Page, StaffDialog, type StaffDraft } from "@/components/organisms";
import { useAction } from "@/libs/hooks/useAction";
import { useListView } from "@/libs/hooks/useListView";
import { useLoad } from "@/libs/hooks/useLoad";
import { useReloadAt } from "@/libs/hooks/useReloadAt";
import { sentNotice } from "@/libs/utils/approvals/model";
import { formatWhen } from "@/libs/utils/orders/model";
import {
  nameOf,
  registrationWarning,
  ROLE_OPTIONS,
  rolesOf,
  STATE_OPTIONS,
  stateView,
  type StaffRow,
} from "@/libs/utils/users/model";
import { usersService } from "@/services/users";
import { useAppDispatch, useAppSelector } from "@/store";
import { useCan } from "@/store/slices/auth";
import { fetchStaff, selectStaff } from "@/store/slices/users";

const PAGE_SIZE = 25;

const columns: DataTableColumn<StaffRow>[] = [
  {
    key: "name",
    header: "Name",
    render: (row) => (
      <>
        <RecordLink to={`/users/${row.id}`}>{nameOf(row)}</RecordLink>
        {registrationWarning(row.registration) ? (
          <div className="mt-1">
            <StatusPill {...registrationWarning(row.registration)!} />
          </div>
        ) : null}
      </>
    ),
  },
  {
    key: "phone",
    header: "Mobile",
    cellClassName: "whitespace-nowrap tabular-nums",
    render: (row) => row.phone,
  },
  { key: "roles", header: "Roles", render: rolesOf },
  { key: "state", header: "State", render: (row) => <StatusPill {...stateView(row.state)} /> },
  {
    key: "signIn",
    header: "Last sign-in",
    cellClassName: "whitespace-nowrap",
    render: (row) => (row.lastSignInAt ? formatWhen(row.lastSignInAt) : "Never"),
  },
  {
    key: "createdBy",
    header: "Created by",
    render: (row) => <Text className="text-[13.5px]">{row.createdBy ?? "—"}</Text>,
  },
];

export function UsersPage() {
  const editor = useCan()("staff:act");
  const dispatch = useAppDispatch();
  const navigate = useNavigate();
  const list = useAppSelector(selectStaff);
  const view = useListView({ state: "", role: "" });
  const query = { ...view.filters, page: view.page, size: PAGE_SIZE };
  const reload = useLoad(() => dispatch(fetchStaff(query)), query);
  const ends = (list.data?.rows ?? []).map((row) => row.suspendedUntil).filter(Boolean);
  useReloadAt(reload, ends.sort()[0]);
  const [adding, setAdding] = useState<"person" | "admin" | null>(null);
  const { busy, error, notice, run, clear } = useAction("Could not add this account");

  function open(kind: "person" | "admin") {
    clear();
    setAdding(kind);
  }

  async function save({ displayName, phone, email, subtypes, reason }: StaffDraft) {
    const done = await run(
      async () => {
        if (adding === "admin") {
          return sentNotice(await usersService.addAdmin({ phone, displayName, email, reason }));
        }
        const { person } = await usersService.add({ phone, displayName, email, subtypes });
        navigate(`/users/${person.id}`, { state: { notice: `${displayName} is added.` } });
        return null;
      },
      (sent) => sent ?? "",
    );
    if (done) setAdding(null);
  }

  return (
    <Page
      title="Platform staff"
      sub="The people who can sign in to this portal, and their roles."
      notice={notice}
      actions={
        editor ? (
          <>
            <Button type="button" onClick={() => open("person")}>
              Add a person
            </Button>
            <Button type="button" variant="line" onClick={() => open("admin")}>
              Add an admin
            </Button>
          </>
        ) : null
      }
    >
      <ListTable
        noun={["person", "people"]}
        state={list}
        arg={query}
        rows={(data) => data.rows}
        total={(data) => data.total}
        size={PAGE_SIZE}
        view={view}
        columns={columns}
        rowKey={(row) => row.id}
        rowTo={(row) => `/users/${row.id}`}
        failed="Could not load staff"
        empty={{ title: "No staff yet", body: "A person that you add shows here." }}
        onRefresh={reload}
        filters={
          <>
            <FilterSelect
              label="State"
              value={view.filters.state}
              options={STATE_OPTIONS}
              onChange={(state) => view.set({ state })}
            />
            <FilterSelect
              label="Role"
              value={view.filters.role}
              options={ROLE_OPTIONS}
              onChange={(role) => view.set({ role })}
            />
          </>
        }
      />
      {adding ? (
        <StaffDialog
          kind={adding}
          saving={busy}
          error={error}
          onClose={() => setAdding(null)}
          onSave={(draft) => void save(draft)}
        />
      ) : null}
    </Page>
  );
}
