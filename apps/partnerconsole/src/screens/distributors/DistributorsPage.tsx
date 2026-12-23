import { useEffect, useRef, useState } from "react";
import { Box, Button, DataTable, Stack, Text } from "@medmate/ui";

import { IconEdit, IconMail, IconPhone, IconTruck } from "@/components/atoms/Icon";
import { FilterBar, SearchField } from "@/components/molecules/FilterBar/FilterBar";
import { StatStrip } from "@/components/molecules/StatStrip/StatStrip";
import { TonePill, hashTone } from "@/components/molecules/TonePill/TonePill";
import { PageActions } from "@/components/organisms/PageChrome/PageActions";
import { useRegisterQuery } from "@/libs/hooks/useRegisterQuery";
import { displayPhone } from "@/libs/utils/phoneUtils";
import { kolkataDay } from "@/libs/utils/dateUtils";
import { expenseRange } from "@/libs/utils/expensesUtils/model";
import { asyncView } from "@/libs/types/asyncState";
import { actionError, problemMessage } from "@/libs/utils/problemMessage";
import { saveServerCsv } from "@/libs/utils/csvUtils/csv";
import { withQuery } from "@/services/http";
import { usePageExport } from "@/components/organisms/PageChrome/PageChromeContext";
import { useAppDispatch, useAppSelector } from "@/store/hooks";
import { useAuthState } from "@/store/slices/auth";
import { ReasonDialog } from "@/components/molecules/ReasonDialog";
import { DistributorForm } from "./components/DistributorForm";
import { StatementModal } from "./components/StatementModal";
import {
  createDistributorRequest,
  loadDistributors,
  loadLedger,
  loadStatement,
  recordPaymentRequest,
  reversePaymentRequest,
  selectDistributorPayment,
  selectDistributorSave,
  selectDistributors,
  selectLedger,
  selectStatement,
  updateDistributorRequest,
} from "@/store/slices/distributors";
import {
  activeCount,
  creditCount,
  distributorAccess,
  filterDistributors,
  inr,
  payload,
  outstandingTone,
  totalOutstanding,
  type Distributor,
  type DistributorDraft,
  type PaymentPayload,
} from "@/libs/utils/distributorsUtils/model";

export function DistributorsPage() {
  const { session } = useAuthState();
  const access = distributorAccess(session?.account.pharmacyRole, session?.account.permissions);
  const dispatch = useAppDispatch();
  const list = asyncView(useAppSelector(selectDistributors));
  const createState = asyncView(useAppSelector(selectDistributorSave));
  const updateState = createState;
  const payState = asyncView(useAppSelector(selectDistributorPayment));
  const payments = asyncView(useAppSelector(selectStatement));
  const editingLedger = asyncView(useAppSelector(selectLedger));
  useEffect(() => {
    void dispatch(loadDistributors());
  }, [dispatch]);
  const register = useRegisterQuery();
  const [editing, setEditing] = useState<Distributor | "new" | null>(null);
  const [statementId, setStatementId] = useState<string | null>(null);
  const [paymentPage, setPaymentPage] = useState(1);
  const [error, setError] = useState<string | null>(null);
  const [reversing, setReversing] = useState<string | null>(null);
  // One key per payment, so a retry after a lost answer is not saved twice.
  const payKey = useRef(crypto.randomUUID());
  useEffect(() => {
    if (!statementId) return;
    if (register.from || register.to) return;
    const range = expenseRange("this-month", kolkataDay());
    register.setQuery({ from: range.from, to: range.to }, { keepPage: true });
  }, [statementId, register, register.from, register.to]);
  useEffect(() => {
    if (!statementId) return;
    if (!register.from && !register.to) return;
    void dispatch(
      loadStatement({
        code: statementId,
        page: paymentPage,
        size: 25,
        from: register.from || undefined,
        to: register.to || undefined,
      }),
    );
  }, [dispatch, statementId, paymentPage, register.from, register.to]);
  const editingCode = editing && editing !== "new" ? editing.id : "";
  useEffect(() => {
    if (!editingCode) return;
    void dispatch(loadLedger({ code: editingCode, page: 1, size: 1 }));
  }, [dispatch, editingCode]);
  const distributors = list.data?.distributors ?? [];
  const rows = filterDistributors(distributors, register.q);
  usePageExport({
    run: () =>
      saveServerCsv(
        "distributors.csv",
        withQuery("/pharmacy/distributors/export", { q: register.q.trim() || undefined }),
      ),
  });
  const statement = distributors.find((row) => row.id === statementId) ?? null;
  const statementView = statement
    ? {
        ...statement,
        transactions: payments.data?.payments ?? statement.transactions ?? [],
      }
    : null;
  const hasLedger =
    (editingLedger.data?.total ?? 0) > 0 ||
    (editing !== "new" && editing ? (editing.transactions?.length ?? 0) > 0 : false);
  const saving = createState.isLoading || updateState.isLoading;

  async function save(draft: DistributorDraft) {
    setError(null);
    const current = editing !== "new" && editing ? editing : null;
    const body = payload(draft);
    const result = current
      ? await dispatch(updateDistributorRequest({ code: current.id, body }))
      : await dispatch(createDistributorRequest(body as ReturnType<typeof payload>));
    const fault = actionError(result, "Could not save this distributor");
    if (fault) {
      setError(fault);
      return;
    }
    setEditing(null);
  }

  function openStatement(distributor: Distributor) {
    setError(null);
    setPaymentPage(1);
    payKey.current = crypto.randomUUID();
    setStatementId(distributor.id);
  }

  async function pay(payment: PaymentPayload) {
    setError(null);
    try {
      const saved = await dispatch(
        recordPaymentRequest({ code: statement!.id, body: payment, key: payKey.current }),
      ).unwrap();
      payKey.current = crypto.randomUUID();
      const count = saved.distributor.transactions?.length ?? (payments.data?.total ?? 0) + 1;
      setPaymentPage(Math.max(1, Math.ceil(count / 25)));
    } catch (error) {
      setError(problemMessage(error, "Could not record the payment"));
    }
  }

  if (list.isLoading) {
    return <Text className="text-sm text-muted">Loading distributors</Text>;
  }

  return (
    <Box className="mx-auto max-w-[1680px]">
      {list.isError ? (
        <Text className="mb-3 text-13 font-bold text-rose">
          {problemMessage(list.error, "Could not load distributors")}
        </Text>
      ) : null}
      {access.create ? (
        <PageActions>
          <Button
            type="button"
            onClick={() => {
              setError(null);
              setEditing("new");
            }}
          >
            Add distributor
          </Button>
        </PageActions>
      ) : null}
      <StatStrip
        items={[
          {
            label: "Distributors",
            value: String(distributors.length),
            hint: `${activeCount(distributors)} active`,
          },
          {
            label: "Total outstanding",
            value: inr(totalOutstanding(distributors)),
            hint: "payable to distributors",
            valueClass: outstandingTone(totalOutstanding(distributors)),
          },
          {
            label: "On credit terms",
            value: String(creditCount(distributors)),
            hint: "credit accounts",
          },
        ]}
      />
      <FilterBar label="Distributor filters">
        <SearchField
          label="Search distributors"
          placeholder="Search name, GSTIN, contact…"
          value={register.q}
          onChange={(value) => register.setQuery({ q: value }, { keepPage: true })}
        />
      </FilterBar>
      <DataTable
        rows={rows}
        rowKey={(distributor) => distributor.id}
        onRowActivate={openStatement}
        empty={
          <Box className="px-7 py-7">
            <Box className="mx-auto mb-3 grid h-11 w-11 place-items-center rounded-xl bg-wash text-mid">
              <IconTruck size={30} />
            </Box>
            <Text className="text-13 text-muted">
              {register.q ? "No distributors match your search." : "No distributors added yet."}
            </Text>
          </Box>
        }
        columns={[
          {
            key: "distributor",
            header: "Distributor",
            render: (distributor) => (
              <Stack direction="row" align="center" className="gap-2.5">
                <Text
                  as="span"
                  className="inline-grid h-[34px] w-[34px] shrink-0 place-items-center rounded-[9px] bg-wash text-mid"
                >
                  <IconTruck size={18} />
                </Text>
                <Box>
                  <Text className="text-13 font-bold text-ink">{distributor.name}</Text>
                  <Text className="text-xs text-muted">
                    {[distributor.city, distributor.state].filter(Boolean).join(", ") || "—"}
                  </Text>
                </Box>
              </Stack>
            ),
          },
          {
            key: "contact",
            header: "Contact",
            render: (distributor) => (
              <>
                <Text className="font-semibold">{distributor.contactPerson || "—"}</Text>
                {distributor.phone ? (
                  <Text className="flex items-center gap-1 text-xs text-muted">
                    <IconPhone size={12} /> {displayPhone(distributor.phone)}
                  </Text>
                ) : null}
                {distributor.email ? (
                  <Text className="flex items-center gap-1 text-xs text-muted">
                    <IconMail size={12} /> {distributor.email}
                  </Text>
                ) : null}
              </>
            ),
          },
          {
            key: "gstin",
            header: "GSTIN / DL No.",
            cellClassName: "text-xs",
            render: (distributor) => (
              <>
                {distributor.gstin || "—"}
                <Text className="text-muted">{distributor.drugLicenceNumber || "—"}</Text>
              </>
            ),
          },
          {
            key: "terms",
            header: "Payment terms",
            render: (distributor) =>
              distributor.paymentTerms ? (
                <TonePill tone={hashTone(distributor.paymentTerms)}>
                  {distributor.paymentTerms}
                </TonePill>
              ) : (
                "—"
              ),
          },
          {
            key: "outstanding",
            header: "Outstanding",
            align: "right",
            cellClassName: (distributor) =>
              `font-bold whitespace-nowrap tabular-nums ${outstandingTone(distributor.outstandingRupees)}`,
            render: (distributor) =>
              distributor.outstandingRupees === 0 ? (
                inr(distributor.outstandingRupees)
              ) : (
                <TonePill tone={distributor.outstandingRupees > 0 ? "rose" : "green"}>
                  {inr(distributor.outstandingRupees)}
                </TonePill>
              ),
          },
          {
            key: "status",
            header: "Status",
            render: (distributor) => (
              <Stack direction="row" wrap className="gap-1.5">
                <TonePill tone={distributor.active ? "green" : "gray"} dot>
                  {distributor.active ? "Active" : "Inactive"}
                </TonePill>
                {distributor.showInPurchases === false ? <TonePill>Hidden</TonePill> : null}
              </Stack>
            ),
          },
          {
            key: "actions",
            header: "",
            render: (distributor) => (
              <Stack direction="row" justify="end" className="gap-1.5">
                <Button
                  type="button"
                  variant="ghost"
                  size="sm"
                  aria-label={`Transactions ${distributor.name}`}
                  onClick={() => openStatement(distributor)}
                >
                  Transactions
                </Button>
                {access.update || access.inactivate ? (
                  <Button
                    type="button"
                    variant="ghost"
                    size="sm"
                    aria-label={`Edit ${distributor.name}`}
                    onClick={() => {
                      setError(null);
                      setEditing(distributor);
                    }}
                  >
                    <IconEdit size={15} />
                  </Button>
                ) : null}
              </Stack>
            ),
          },
        ]}
      />
      {editing ? (
        <DistributorForm
          distributor={editing === "new" ? null : editing}
          access={access}
          saving={saving}
          error={error}
          hasLedger={hasLedger}
          onClose={() => setEditing(null)}
          onSave={(draft) => void save(draft)}
        />
      ) : null}
      {statementView ? (
        <StatementModal
          distributor={statementView}
          canPay={access.pay}
          saving={payState.isLoading}
          error={error}
          page={paymentPage}
          size={payments.data?.size ?? 25}
          total={payments.data?.total ?? statementView.transactions?.length ?? 0}
          purchaseTotal={payments.data?.purchaseTotalRupees}
          paymentTotal={payments.data?.paymentTotalRupees}
          returnTotal={payments.data?.returnTotalRupees}
          from={register.from}
          to={register.to}
          onRange={(from, to) => {
            setPaymentPage(1);
            register.setQuery({ from, to }, { keepPage: true });
          }}
          onPage={setPaymentPage}
          onClose={() => setStatementId(null)}
          onPay={(payment) => void pay(payment)}
          onReverse={(paymentId) => {
            setError(null);
            setReversing(paymentId);
          }}
        />
      ) : null}
      {statement && reversing ? (
        <ReasonDialog
          title={`Reverse ${reversing}`}
          body="The payment stays in the list. An opposite entry puts the amount back on the outstanding."
          action="Reverse payment"
          saving={payState.isLoading}
          error={error}
          onClose={() => {
            setError(null);
            setReversing(null);
          }}
          onConfirm={async (reason) => {
            setError(null);
            const result = await dispatch(
              reversePaymentRequest({ code: statement.id, paymentId: reversing, reason }),
            );
            const fault = actionError(result, "Could not reverse the payment");
            if (fault) setError(fault);
            else setReversing(null);
          }}
        />
      ) : null}
    </Box>
  );
}
