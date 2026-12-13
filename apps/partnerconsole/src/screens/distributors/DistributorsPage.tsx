import { useEffect, useState, type ChangeEvent } from "react";
import {
  Box,
  Button,
  CardLine,
  FilterField,
  FitText,
  Heading,
  Input,
  Stack,
  Text,
} from "@medmate/ui";

import { IconEdit, IconMail, IconPhone, IconTruck } from "@/components/atoms/Icon";
import { useRegisterQuery } from "@/libs/hooks/useRegisterQuery";
import { displayPhone } from "@/libs/utils/phoneUtils";
import { asyncView } from "@/libs/types/asyncState";
import { actionError, problemMessage } from "@/libs/utils/problemMessage";
import { useAppDispatch, useAppSelector } from "@/store/hooks";
import { useAuthState } from "@/store/slices/auth";
import { DistributorForm } from "./components/DistributorForm";
import { StatementModal } from "./components/StatementModal";
import {
  createDistributorRequest,
  loadDistributors,
  loadLedger,
  loadStatement,
  recordPaymentRequest,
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
  useEffect(() => {
    if (!statementId) return;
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
    const onlyInactive =
      current && !access.update && access.inactivate && !draft.active && current.active;
    const body = onlyInactive ? { active: false as const } : payload(draft);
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

  async function pay(payment: PaymentPayload) {
    setError(null);
    try {
      const saved = await dispatch(
        recordPaymentRequest({ code: statement!.id, body: payment }),
      ).unwrap();
      const count = saved.distributor.transactions?.length ?? (payments.data?.total ?? 0) + 1;
      setPaymentPage(Math.max(1, Math.ceil(count / 25)));
    } catch (error) {
      setError(problemMessage(error, "Could not record the payment"));
    }
  }

  if (list.isLoading) {
    return <Text className="text-[13.5px] text-muted">Loading distributors</Text>;
  }

  return (
    <Box className="mx-auto max-w-[1680px]">
      {list.isError ? (
        <Text className="mb-3 text-[12.5px] font-bold text-rose">
          {problemMessage(list.error, "Could not load distributors")}
        </Text>
      ) : null}
      <Box className="mb-[22px] grid min-w-0 grid-cols-[repeat(auto-fit,minmax(min(100%,168px),1fr))] gap-4">
        <Stat
          label="Distributors"
          value={String(distributors.length)}
          hint={`${activeCount(distributors)} active`}
        />
        <Stat
          label="Total outstanding"
          value={inr(totalOutstanding(distributors))}
          hint="payable to distributors"
          valueClass={outstandingTone(totalOutstanding(distributors))}
        />
        <Stat
          label="On credit terms"
          value={String(creditCount(distributors))}
          hint="credit accounts"
        />
      </Box>
      <Stack direction="row" align="end" wrap className="mb-4 gap-3">
        <Heading level={2} className="text-[16px]">
          Distributor directory
        </Heading>
        <Box className="flex-1" />
        <FilterField label="Search" className="w-[260px]">
          <Input
            aria-label="Search distributors"
            placeholder="Search name, GSTIN, contact…"
            value={register.q}
            onChange={(event: ChangeEvent<HTMLInputElement>) =>
              register.setQuery({ q: event.target.value }, { keepPage: true })
            }
          />
        </FilterField>
        {access.create ? (
          <Button
            type="button"
            onClick={() => {
              setError(null);
              setEditing("new");
            }}
          >
            Add distributor
          </Button>
        ) : null}
      </Stack>
      <Box className="overflow-hidden rounded-md border border-line bg-paper shadow-sm">
        <Box className="overflow-x-auto">
          <table className="w-full border-separate border-spacing-0 text-[13px]">
            <thead>
              <tr>
                {[
                  "Distributor",
                  "Contact",
                  "GSTIN / DL No.",
                  "Payment terms",
                  "Outstanding",
                  "Status",
                  "",
                ].map((heading) => (
                  <th
                    key={heading || "actions"}
                    className="sticky top-0 z-[1] border-b border-line bg-wash-2 px-3.5 py-[11px] text-left text-xs font-bold tracking-[0.07em] text-muted uppercase"
                  >
                    {heading}
                  </th>
                ))}
              </tr>
            </thead>
            <tbody>
              {rows.map((distributor) => (
                <tr key={distributor.id}>
                  <td className="border-t border-line px-3.5 py-3">
                    <Stack direction="row" align="center" className="gap-2.5">
                      <Text
                        as="span"
                        className="inline-grid h-[34px] w-[34px] shrink-0 place-items-center rounded-[9px] bg-wash text-mid"
                      >
                        <IconTruck size={18} />
                      </Text>
                      <Box>
                        <Text className="text-[13px] font-bold text-ink">{distributor.name}</Text>
                        <Text className="text-[11.5px] text-muted">
                          {[distributor.city, distributor.state].filter(Boolean).join(", ") || "—"}
                        </Text>
                      </Box>
                    </Stack>
                  </td>
                  <td className="border-t border-line px-3.5 py-3">
                    <Text className="font-semibold">{distributor.contactPerson || "—"}</Text>
                    {distributor.phone ? (
                      <Text className="flex items-center gap-1 text-[11.5px] text-muted">
                        <IconPhone size={12} /> {displayPhone(distributor.phone)}
                      </Text>
                    ) : null}
                    {distributor.email ? (
                      <Text className="flex items-center gap-1 text-[11.5px] text-muted">
                        <IconMail size={12} /> {distributor.email}
                      </Text>
                    ) : null}
                  </td>
                  <td className="border-t border-line px-3.5 py-3 font-mono text-[12px]">
                    {distributor.gstin || "—"}
                    <Text className="text-muted">{distributor.drugLicenceNumber || "—"}</Text>
                  </td>
                  <td className="border-t border-line px-3.5 py-3">
                    {distributor.paymentTerms || "—"}
                  </td>
                  <td
                    className={`border-t border-line px-3.5 py-3 text-right font-bold whitespace-nowrap tabular-nums ${outstandingTone(distributor.outstandingRupees)}`}
                  >
                    {inr(distributor.outstandingRupees)}
                  </td>
                  <td className="border-t border-line px-3.5 py-3">
                    <Text
                      as="span"
                      className={`inline-flex items-center gap-1.5 rounded-full px-[9px] py-[3px] text-[11px] font-bold ${distributor.active ? "bg-wash text-mid" : "bg-gray-pill text-muted"}`}
                    >
                      <Box className="inline-block h-1.5 w-1.5 rounded-full bg-current" />
                      {distributor.active ? "Active" : "Inactive"}
                    </Text>
                  </td>
                  <td className="border-t border-line px-3.5 py-3">
                    <Stack direction="row" justify="end" className="gap-1.5">
                      <Button
                        type="button"
                        variant="ghost"
                        size="sm"
                        aria-label={`Transactions ${distributor.name}`}
                        onClick={() => {
                          setError(null);
                          setPaymentPage(1);
                          setStatementId(distributor.id);
                        }}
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
                  </td>
                </tr>
              ))}
              {rows.length === 0 ? (
                <tr>
                  <td colSpan={7} className="px-7 py-7 text-center text-muted">
                    <Box className="mx-auto mb-3 grid h-11 w-11 place-items-center rounded-xl bg-wash text-mid">
                      <IconTruck size={30} />
                    </Box>
                    <Text className="text-[13px] text-muted">
                      {register.q
                        ? "No distributors match your search."
                        : "No distributors added yet."}
                    </Text>
                  </td>
                </tr>
              ) : null}
            </tbody>
          </table>
        </Box>
      </Box>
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
        />
      ) : null}
    </Box>
  );
}

function Stat({
  label,
  value,
  hint,
  valueClass = "text-dark",
}: {
  label: string;
  value: string;
  hint: string;
  valueClass?: string;
}) {
  return (
    <Box className="min-w-0 max-w-full overflow-hidden rounded-md border border-line bg-paper p-4 shadow-sm">
      <CardLine className="text-[12px] font-bold tracking-[0.04em] text-muted uppercase">
        {label}
      </CardLine>
      <FitText className={`mt-1 font-display text-[22px] font-extrabold ${valueClass}`}>
        {value}
      </FitText>
      <CardLine className="mt-1 text-[12px] text-muted">{hint}</CardLine>
    </Box>
  );
}
