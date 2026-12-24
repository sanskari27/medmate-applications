import { Button, Text } from "@medmate/ui";
import { AccountNumber } from "@/components/molecules/AccountNumber";
import { ActionDialog } from "@/components/molecules/ActionDialog";
import { BankProof } from "@/components/molecules/BankProof";
import { PlainTable } from "@/components/molecules/PlainTable";
import { RequestLink } from "@/components/molecules/RequestLink";
import { FactList, Section, type Fact } from "@/components/molecules/Section";
import { StatusPill } from "@/components/molecules/StatusPill";
import type { BankChange } from "@/libs/types/payouts";
import { sentNotice } from "@/libs/utils/approvals/model";
import { formatWhen } from "@/libs/utils/orders/model";
import { accountText, changeView, shopName } from "@/libs/utils/payouts/model";
import { payoutsService } from "@/services/payouts";
import { useCan } from "@/store/slices/auth";
import type { ShopPart } from "../ShopPayoutsPage";
import { BankDialog } from "./BankDialog";

function Details({ change, shop }: { change: BankChange } & Pick<ShopPart, "shop">) {
  const { account } = change;
  const bank = account.kind === "bank";
  const items: Fact[] = [
    ...(bank ? ([["Account holder", account.holder]] satisfies Fact[]) : []),
    [
      bank ? "Account number" : "UPI id",
      <AccountNumber account={account} pharmacyId={shop.pharmacyId} pharmacy={shop.pharmacy} />,
    ],
    ...(bank ? ([["IFSC", account.ifsc]] satisfies Fact[]) : []),
    [
      "Recorded",
      `${formatWhen(change.recordedAt)}${change.recordedBy ? ` by ${change.recordedBy}` : ""}`,
    ],
  ];
  return (
    <div className="grid justify-items-start gap-3">
      <FactList columns={2} items={items} />
      <BankProof
        key={account.id}
        pharmacyId={shop.pharmacyId}
        bankId={account.id}
        pharmacy={shop.pharmacy}
      />
    </div>
  );
}

export function ShopBank({ shop, action, asked, ask, close }: ShopPart) {
  const payer = useCan()("payouts:act");
  const { busy, error, change } = action;
  const waiting = shop.bank.find((row) => row.state === "waiting");
  const used = shop.bank.find((row) => row.state === "confirmed");
  const rest = shop.bank.filter((row) => row !== waiting && row !== used);
  const name = shopName(shop.pharmacy);

  return (
    <>
      {waiting ? (
        <Section title="New bank details, on hold">
          <Text className="mb-3 max-w-[75ch] text-[13.5px] text-ink-2">
            Call the owner on <b>{waiting.phone ?? "no stored number"}</b> and compare the account
            with the proof. It is the number from before the change. Do not use a number from the
            message that asked for the change.
          </Text>
          <Details key={waiting.account.id} change={waiting} shop={shop} />
          {waiting.request ? (
            <Text className="mt-3 text-[13.5px]">
              The call was made. An admin must confirm the details now.{" "}
              <RequestLink id={waiting.request} />
            </Text>
          ) : null}
          {payer ? (
            <div className="mt-4 flex flex-wrap justify-between gap-2">
              {waiting.request ? (
                <span />
              ) : (
                <Button type="button" variant="line" onClick={() => ask("confirm")}>
                  Confirm bank details
                </Button>
              )}
              <Button type="button" variant="rose" onClick={() => ask("refuse")}>
                Refuse bank details
              </Button>
            </div>
          ) : null}
        </Section>
      ) : null}
      <Section
        title="Bank details in use"
        action={
          payer ? (
            <Button type="button" size="sm" variant="line" onClick={() => ask("record")}>
              Record bank details
            </Button>
          ) : null
        }
      >
        {used ? (
          <Details key={used.account.id} change={used} shop={shop} />
        ) : (
          <Text className="text-[13.5px] text-muted">
            Bank details missing. Nothing can be paid, and the amounts stay due.
          </Text>
        )}
      </Section>
      {rest.length > 0 ? (
        <Section title="Earlier bank details" flush>
          <PlainTable
            caption="Earlier bank details"
            columns={[
              {
                key: "account",
                header: "Account",
                render: (row) => accountText(row.account),
              },
              {
                key: "state",
                header: "State",
                render: (row) => <StatusPill {...changeView(row.state)} />,
              },
              {
                key: "recorded",
                header: "Recorded",
                render: (row) => `${formatWhen(row.recordedAt)}, ${row.recordedBy ?? "—"}`,
              },
            ]}
            rows={rest}
            rowKey={(row) => row.account.id}
          />
        </Section>
      ) : null}
      {asked === "record" ? (
        <BankDialog
          name={name}
          busy={busy}
          error={error}
          onClose={close}
          onConfirm={(body) =>
            void change(
              () => payoutsService.recordBank(shop.pharmacyId, body),
              "The bank details are recorded and on hold. Call the owner now.",
            ).then((done) => done && close())
          }
        />
      ) : null}
      {(asked === "confirm" || asked === "refuse") && waiting ? (
        <ActionDialog
          title={
            asked === "confirm" ? "Confirm the new bank details?" : "Refuse the new bank details?"
          }
          confirm={asked === "confirm" ? "Send for approval" : "Refuse bank details"}
          tone={asked === "confirm" ? "plain" : "danger"}
          secondPerson={
            asked === "confirm" ? "An admin decides this. Nothing changes before that." : undefined
          }
          reason={{
            label: "Result of the call",
            hint: "For example: called at 14:30, the owner named the new bank.",
            limit: 500,
          }}
          busy={busy}
          error={error}
          onClose={close}
          onConfirm={(reason) =>
            void (
              asked === "confirm"
                ? change(
                    () => payoutsService.confirmBank(shop.pharmacyId, waiting.account.id, reason),
                    sentNotice,
                  )
                : change(
                    () => payoutsService.refuseBank(shop.pharmacyId, waiting.account.id, reason),
                    "The new bank details are refused.",
                  )
            ).then((done) => done && close())
          }
        >
          <p className="m-0">
            {asked === "confirm"
              ? `Continue only after the owner of ${name} said on ${waiting.phone ?? "the phone"} that ${accountText(waiting.account)} is right.`
              : used
                ? `The details in use stay as they are, and the owner of ${name} gets a message.`
                : `${name} then has no bank details, and nothing can be paid.`}
          </p>
        </ActionDialog>
      ) : null}
    </>
  );
}
