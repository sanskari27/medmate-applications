import { useState } from "react";
import { useParams } from "react-router-dom";
import { Button, Text } from "@medmate/ui";
import { DocumentPreview } from "@/components/molecules/DocumentPreview";
import { ModalDialog } from "@/components/molecules/ModalDialog";
import { Notice } from "@/components/molecules/Notice";
import { PageBar } from "@/components/molecules/PageBar";
import { PlainTable } from "@/components/molecules/PlainTable";
import { RecordLink } from "@/components/molecules/RecordLink";
import { RequestLink } from "@/components/molecules/RequestLink";
import { FactList, Section } from "@/components/molecules/Section";
import { StatusPill } from "@/components/molecules/StatusPill";
import { LoadedRecord, RecordPage } from "@/components/organisms";
import { useAsked } from "@/libs/hooks/useAsked";
import { useListView } from "@/libs/hooks/useListView";
import { useLoad } from "@/libs/hooks/useLoad";
import { useRecordAction } from "@/libs/hooks/useRecordAction";
import type { CashAccount, CashDeposit, CashLine } from "@/libs/types/riderCash";
import { sentNotice } from "@/libs/utils/approvals/model";
import { formatWhen, money } from "@/libs/utils/orders/model";
import { recentHandIn, riderName } from "@/libs/utils/riderCash/model";
import { isMore } from "@/libs/utils/rupees";
import { riderCashService } from "@/services/riderCash";
import { useAppDispatch, useAppSelector } from "@/store";
import { useCan } from "@/store/slices/auth";
import { ENTRIES, fetchCashAccount, selectCashAccount } from "@/store/slices/riderCash";
import { cashColumnsFor } from "./components/cashColumns";
import { CorrectDialog } from "./components/CorrectDialog";
import { HandInDialog } from "./components/HandInDialog";
import { RiderDay } from "./components/RiderDay";
import { ShortageDialog } from "./components/ShortageDialog";

const BACK = { to: "/rider-cash", label: "Rider cash" };

type Asked = "deposit" | "repayment" | "shortage" | CashLine;

export function RiderAccountPage() {
  const { accountId = "" } = useParams();
  const dispatch = useAppDispatch();
  const account = useAppSelector(selectCashAccount);
  const { page } = useListView({});
  const key = `${accountId}/${page}`;
  const reload = useLoad(() => dispatch(fetchCashAccount(key)), key);
  return (
    <LoadedRecord
      title="Cash of a rider"
      back={BACK}
      state={account}
      arg={key}
      loading="Loading the cash of this rider"
      failed="Could not open the cash of this rider"
      onRetry={reload}
    >
      {(data) => <Account key={accountId} data={data} id={key} reload={reload} />}
    </LoadedRecord>
  );
}

function Account({ data, id, reload }: { data: CashAccount; id: string; reload: () => void }) {
  const { rider, wallet, entries, waiting } = data;
  const accountId = rider.accountId;
  const name = riderName(rider);
  const payer = useCan()("payouts:act");
  const view = useListView({});
  const action = useRecordAction(fetchCashAccount, selectCashAccount, id);
  const { busy, error, notice, change } = action;
  const { asked, ask, close, problem } = useAsked<Asked>(action, () => [
    rider.owed,
    rider.lastDepositAt,
    waiting.map((row) => row.id),
    // A new collection changes nothing about the money on the desk.
    entries.filter((row) => row.kind !== "collected").map((row) => [row.id, row.left]),
  ]);
  const [photo, setPhoto] = useState<CashLine | null>(null);
  const closePhoto = () => setPhoto(null);

  function open(what: Asked) {
    ask(what);
    // Somebody else may have recorded the same money a minute ago.
    reload();
  }

  async function run<Result>(work: () => Promise<Result>, done: (result: Result) => string) {
    if (await change(work, done)) close();
  }

  function handIn(what: "deposit" | "repayment", form: FormData, key: string) {
    return run(
      () => riderCashService.handIn(accountId, `${what}s`, key, form),
      (saved: CashDeposit) =>
        `Receipt ${saved.receipt}: ${money(saved.amount)} from ${name} is recorded. The rider holds ${money(saved.held)}${Number(saved.owed) ? ` and owes ${money(saved.owed)}` : ""} now.`,
    );
  }

  function button(what: "deposit" | "repayment", label: string) {
    return (
      <Button
        type="button"
        variant={what === "deposit" ? undefined : "line"}
        onClick={() => open(what)}
      >
        {label}
      </Button>
    );
  }

  const holds = isMore(rider.held, "0");
  const owes = isMore(rider.owed, "0");
  const columns = [
    ...cashColumnsFor(entries),
    {
      key: "act",
      header: <span className="sr-only">Actions</span>,
      align: "right" as const,
      cellClassName: "whitespace-nowrap",
      render: (row: CashLine) => (
        <span className="inline-flex gap-1.5">
          {row.photo ? (
            <Button
              type="button"
              size="sm"
              variant="ghost"
              aria-label={`Show photo of receipt ${row.receipt}`}
              onClick={() => setPhoto(row)}
            >
              Photo
            </Button>
          ) : null}
          {payer && row.left && isMore(row.left, "0") ? (
            <Button
              type="button"
              size="sm"
              variant="line"
              aria-label={`Correct receipt ${row.receipt}`}
              onClick={() => open(row)}
            >
              Correct
            </Button>
          ) : null}
        </span>
      ),
    },
  ];

  return (
    <RecordPage
      title={`Cash of ${name}`}
      back={BACK}
      status={
        rider.late ? (
          <StatusPill tone="bad" label="Late deposit" />
        ) : owes ? (
          <StatusPill tone="warn" label="Owes money" />
        ) : null
      }
      sub={
        <RecordLink to={`/riders/${accountId}`} right="rider-bank:read">
          Open rider
        </RecordLink>
      }
      notice={notice}
      error={problem}
      warnings={
        <>
          {rider.late ? (
            <Notice tone="warn">
              The oldest cash that was not handed in is from {formatWhen(rider.oldestAt!)}. Deposits
              settle the oldest collections first.
            </Notice>
          ) : null}
          {waiting.map((row) => (
            <Notice key={row.id} tone="info">
              {row.kind === "shortage" ? "Missing cash" : "A correction"} of {money(row.amount)}{" "}
              waits for an admin. The amounts on this page do not contain it yet.{" "}
              <RequestLink id={row.id} own={row.mine} />
            </Notice>
          ))}
        </>
      }
      actions={
        payer && (holds || owes) ? (
          <>
            {holds ? button("deposit", "Record deposit") : null}
            {owes ? button("repayment", "Record repayment") : null}
          </>
        ) : null
      }
      danger={
        payer && holds ? (
          <Button type="button" variant="rose" onClick={() => open("shortage")}>
            Record missing cash
          </Button>
        ) : null
      }
      tabs={[
        {
          id: "cash",
          label: "Cash",
          content: (
            <>
              <Section title="Now">
                <FactList
                  columns={4}
                  items={[
                    ["MedMate's cash held", money(rider.held)],
                    ["Owes MedMate", money(rider.owed)],
                    ["Wallet, the rider's own money", money(wallet)],
                    ["Last deposit", rider.lastDepositAt && formatWhen(rider.lastDepositAt)],
                    ["Phone", rider.phone],
                  ]}
                />
              </Section>
              <Section title="Entries, the newest first" flush>
                {entries.length > 0 ? (
                  <PlainTable
                    caption="Entries, the newest first"
                    columns={columns}
                    rows={entries}
                    rowKey={(row) => row.id}
                  />
                ) : (
                  <Text className="p-4 text-[13.5px] text-muted">
                    {data.total > 0
                      ? "This page is empty. Go back to the first page."
                      : "This rider has never held cash for MedMate."}
                  </Text>
                )}
                <PageBar page={data.page} size={ENTRIES} total={data.total} onPage={view.setPage} />
              </Section>
            </>
          ),
        },
        { id: "day", label: "Daily statement", content: <RiderDay accountId={accountId} /> },
      ]}
    >
      {asked === "deposit" || asked === "repayment" ? (
        <HandInDialog
          what={asked}
          name={name}
          phone={rider.name && rider.phone}
          most={asked === "deposit" ? rider.held : rider.owed}
          recent={recentHandIn(asked, rider, entries)}
          busy={busy}
          error={error}
          onClose={close}
          onConfirm={(form, key) => void handIn(asked, form, key)}
        />
      ) : null}
      {asked === "shortage" ? (
        <ShortageDialog
          name={name}
          held={rider.held}
          busy={busy}
          error={error}
          onClose={close}
          onConfirm={(amount, reason) =>
            void run(() => riderCashService.shortage(accountId, amount, reason), sentNotice)
          }
        />
      ) : null}
      {asked && typeof asked === "object" ? (
        <CorrectDialog
          line={asked}
          left={asked.left!}
          rider={rider}
          busy={busy}
          error={error}
          onClose={close}
          onConfirm={(body, key) =>
            void run(
              () => riderCashService.correct(accountId, asked.id, key, body),
              (receipt) =>
                receipt
                  ? sentNotice(receipt)
                  : `${money(body.amount)} of receipt ${asked.receipt} is taken back.`,
            )
          }
        />
      ) : null}
      {photo ? (
        <ModalDialog
          title={`Photo of receipt ${photo.receipt}`}
          titleId="cash-photo-title"
          width="wide"
          onClose={closePhoto}
        >
          <DocumentPreview
            fileKey={photo.id}
            label={`Photo of receipt ${photo.receipt}`}
            load={() => riderCashService.photo(accountId, photo.id)}
          />
          <Button type="button" variant="line" className="mt-4 ml-auto" onClick={closePhoto}>
            Close
          </Button>
        </ModalDialog>
      ) : null}
    </RecordPage>
  );
}
