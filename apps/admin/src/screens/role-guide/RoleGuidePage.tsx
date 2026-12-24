import { type DataTableColumn, Text } from "@medmate/ui";
import { EmptyState } from "@/components/molecules/EmptyState";
import { Loaded } from "@/components/molecules/PageStates";
import { PlainTable } from "@/components/molecules/PlainTable";
import { Section } from "@/components/molecules/Section";
import { Page } from "@/components/organisms";
import { useLoad } from "@/libs/hooks/useLoad";
import { guideRows, type GuideRow } from "@/libs/utils/roleGuide/model";
import { useAppDispatch, useAppSelector } from "@/store";
import { useAuthState } from "@/store/slices/auth";
import { fetchRoleGuide, selectRoleGuide } from "@/store/slices/roleGuide";

export function RoleGuidePage() {
  const dispatch = useAppDispatch();
  const guide = useAppSelector(selectRoleGuide);
  const account = useAuthState().session?.account;
  const reload = useLoad(() => dispatch(fetchRoleGuide()));
  const mine = account?.accountType === "admin" ? ["admin"] : (account?.subtypes ?? []);

  return (
    <Page
      title="Role guide"
      sub={
        <>
          <Text>What each role can open and do. The server uses this same list.</Text>
          <Text>
            Read: can see it. Prepare: can ask, and another person decides. Act: can do it.
          </Text>
        </>
      }
    >
      <Loaded
        state={guide}
        loading="Loading the role guide"
        failed="Could not load the role guide"
        onRetry={reload}
      >
        {(data) => {
          const rows = guideRows(data);
          const columns: DataTableColumn<GuideRow>[] = [
            {
              key: "area",
              header: "Area",
              cellClassName: "font-bold text-dark",
              render: (row) => row.area,
            },
            ...data.roles.map((role, index) => ({
              key: role.key,
              header: mine.includes(role.key) ? `${role.label} (you)` : role.label,
              cellClassName: "whitespace-nowrap text-ink-2",
              render: (row: GuideRow) =>
                row.cells[index] || (
                  <span className="text-muted">
                    <span aria-hidden>–</span>
                    <span className="sr-only">No access</span>
                  </span>
                ),
            })),
          ];
          return rows.length === 0 ? (
            <EmptyState title="No roles yet" body="The server sent an empty list of roles." />
          ) : (
            <Section title="Rights by area" flush>
              <PlainTable
                caption="Rights by area and role"
                columns={columns}
                rows={rows}
                rowKey={(row) => row.area}
              />
            </Section>
          );
        }}
      </Loaded>
    </Page>
  );
}
