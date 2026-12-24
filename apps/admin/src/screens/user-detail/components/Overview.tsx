import type { DataTableColumn } from "@medmate/ui";
import { MaskedValue } from "@/components/molecules/MaskedValue";
import { Loaded } from "@/components/molecules/PageStates";
import { PlainTable } from "@/components/molecules/PlainTable";
import { RecordLink } from "@/components/molecules/RecordLink";
import { FactList, Section, type Fact } from "@/components/molecules/Section";
import { useLoad } from "@/libs/hooks/useLoad";
import { codeLabel } from "@/libs/utils/codeLabel";
import { formatWhen } from "@/libs/utils/orders/model";
import { guideRows } from "@/libs/utils/roleGuide/model";
import { nameOf, type StaffPerson } from "@/libs/utils/users/model";
import { usersService } from "@/services/users";
import { useAppDispatch, useAppSelector } from "@/store";
import { fetchRoleGuide, selectRoleGuide } from "@/store/slices/roleGuide";

type Device = StaffPerson["devices"][number] & { key: number };

const deviceColumns: DataTableColumn<Device>[] = [
  {
    key: "name",
    header: "Device",
    render: (row) => `${row.name ?? "Unknown"}${row.current ? " (this device)" : ""}`,
  },
  {
    key: "at",
    header: "Signed in",
    render: (row) => (row.signedInAt ? formatWhen(row.signedInAt) : "Unknown"),
  },
];

function emailText({ email, emailConfirmed }: StaffPerson) {
  if (!email) return "No address";
  return `${email} (${emailConfirmed ? "confirmed" : "not confirmed"})`;
}

/** What each role of this person allows, from the same list that the server uses. */
function Roles({ keys }: { keys: string[] }) {
  const dispatch = useAppDispatch();
  const guide = useAppSelector(selectRoleGuide);
  const reload = useLoad(() => dispatch(fetchRoleGuide()));
  return (
    <Loaded
      state={guide}
      loading="Loading what the roles allow"
      failed="Could not load what the roles allow"
      onRetry={reload}
    >
      {(data) => {
        const rows = guideRows(data);
        return (
          <div className="grid gap-4 text-[13.5px] sm:grid-cols-2">
            {keys.map((key) => {
              const at = data.roles.findIndex((role) => role.key === key);
              return (
                <div key={key}>
                  <p className="m-0 font-bold text-dark">
                    {data.roles[at]?.label ?? codeLabel(key)}
                  </p>
                  <ul className="mt-1 text-ink-2">
                    {rows
                      .filter((row) => row.cells[at])
                      .map((row) => (
                        <li key={row.area}>{`${row.area}: ${row.cells[at]}`}</li>
                      ))}
                  </ul>
                </div>
              );
            })}
          </div>
        );
      }}
    </Loaded>
  );
}

export function Overview({ data }: { data: StaffPerson }) {
  const { person, work, devices } = data;
  const facts: Fact[] = [
    [
      "Mobile",
      <MaskedValue
        key={person.id}
        name={`mobile of ${nameOf(person)}`}
        masked={person.phone}
        right="staff:act"
        reveal={(reason) => usersService.number(person.id, reason)}
      />,
    ],
    ["Email address", emailText(data)],
    ["Last sign-in", person.lastSignInAt ? formatWhen(person.lastSignInAt) : "Never"],
    ["Added on", formatWhen(person.createdAt)],
    ["Added by", person.createdBy],
  ];
  if (data.recoveryCodes !== undefined) {
    facts.push(["Recovery codes left", String(data.recoveryCodes)]);
  }
  const keys = [...(person.accountType === "admin" ? ["admin"] : []), ...person.roles];

  return (
    <>
      <Section title="Account">
        <FactList columns={3} items={facts} />
      </Section>
      <Section title="Roles and what they allow">
        <Roles keys={keys} />
      </Section>
      <Section title="Open work">
        {work.cases.length + work.sheets.length === 0 ? (
          <p className="m-0 text-[13.5px] text-muted">No open work.</p>
        ) : (
          <ul className="m-0 grid gap-1 p-0 text-[13.5px]">
            {work.cases.map((item) => (
              <li key={item.id} className="list-none">
                <RecordLink to={`/support/cases/${item.id}`} right="support:read">
                  {item.ticket}
                </RecordLink>{" "}
                {item.subject}
              </li>
            ))}
            {work.sheets.map((sheet) => (
              <li key={sheet.id} className="list-none">
                Opening stock:{" "}
                <RecordLink to={`/inventory-prep/${sheet.id}`} right="catalog:act">
                  {sheet.name}
                </RecordLink>
              </li>
            ))}
          </ul>
        )}
      </Section>
      <Section title="Devices" flush={devices.length > 0}>
        {devices.length === 0 ? (
          <p className="m-0 text-[13.5px] text-muted">Not signed in on any device.</p>
        ) : (
          <PlainTable
            caption="Devices"
            columns={deviceColumns}
            rows={devices.map((device, key) => ({ ...device, key }))}
            rowKey={(row) => String(row.key)}
          />
        )}
      </Section>
    </>
  );
}
