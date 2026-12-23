import { useEffect, useState } from "react";
import { Box, Button, DataTable, Stack, Text } from "@medmate/ui";

import { IconPlus } from "@/components/atoms/Icon";

import { DateRangePicker } from "@/components/molecules/DateRangePicker/DateRangePicker";
import { FilterBar, FilterSelect, SearchField } from "@/components/molecules/FilterBar/FilterBar";
import { StatStrip } from "@/components/molecules/StatStrip/StatStrip";
import { TonePill, NameCell, hashTone } from "@/components/molecules/TonePill/TonePill";
import { PageBar } from "@/components/molecules/PageBar";
import { asyncView } from "@/libs/types/asyncState";
import { actionError, problemMessage } from "@/libs/utils/problemMessage";
import { saveServerCsv } from "@/libs/utils/csvUtils/csv";
import { withQuery } from "@/services/http";
import { PageActions } from "@/components/organisms/PageChrome/PageActions";
import { usePageExport } from "@/components/organisms/PageChrome/PageChromeContext";
import { useAppDispatch, useAppSelector } from "@/store/hooks";
import { useAuthState } from "@/store/slices/auth";
import { useDebounced } from "@/libs/hooks/useDebounced";
import { useRegisterQuery } from "@/libs/hooks/useRegisterQuery";
import { ReasonDialog } from "@/components/molecules/ReasonDialog";
import { ExpenseDialog } from "./components/ExpenseDialog";
import { OpeningCashDialog } from "./components/OpeningCashDialog";
import {
  EXPENSE_PRESETS,
  canCreateExpense,
  displayPartyName,
  downloadFile,
  expenseDate,
  expensePdf,
  expensesFromCsv,
  expenseRange,
  inr,
  kolkataDate,
  payLabel,
  type ExpensePreset,
  type ExpenseRow,
} from "@/libs/utils/expensesUtils/model";
import {
  createExpenseRequest,
  exportExpensesRequest,
  loadExpenses,
  saveOpeningCashRequest,
  selectExpenseSave,
  selectExpenses,
  voidExpenseRequest,
} from "@/store/slices/expenses";

export function ExpensesPage() {
  const { session } = useAuthState();
  const canCreate = canCreateExpense(session?.account.pharmacyRole, session?.account.permissions);
  const today = kolkataDate(new Date());
  const register = useRegisterQuery();
  const stored = register.get("preset");
  const preset: ExpensePreset = EXPENSE_PRESETS.some((item) => item.key === stored)
    ? (stored as ExpensePreset)
    : "this-month";
  const category = register.get("category") || "all";
  const [creating, setCreating] = useState(false);
  const [counting, setCounting] = useState(false);
  const [voiding, setVoiding] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const dispatch = useAppDispatch();
  const needle = useDebounced(register.q.trim());
  const range = expenseRange(preset, today, register.from, register.to);
  const list = asyncView(useAppSelector(selectExpenses));
  const createState = asyncView(useAppSelector(selectExpenseSave));
  useEffect(() => {
    void dispatch(
      loadExpenses({
        page: register.page,
        size: 25,
        from: range.from,
        to: range.to,
        category,
        q: needle || undefined,
      }),
    );
  }, [category, dispatch, needle, range.from, range.to, register.page]);
  const summary = list.data?.summary;
  const rows = list.data?.expenses ?? [];
  const categories = list.data?.categories ?? [];

  function choosePreset(next: ExpensePreset) {
    register.setQuery({
      preset: next,
      from: next === "custom" ? range.from : null,
      to: next === "custom" ? range.to : null,
    });
  }

  const expenseExport = {
    from: range.from,
    to: range.to,
    category,
    q: needle || undefined,
  };
  usePageExport({
    run: () => saveServerCsv("expenses.csv", withQuery("/pharmacy/expenses/export", expenseExport)),
  });

  async function downloadPdf() {
    try {
      const saved = await dispatch(exportExpensesRequest(expenseExport)).unwrap();
      downloadFile("expenses.pdf", expensePdf(expensesFromCsv(saved)), "application/pdf");
    } catch (error) {
      setError(problemMessage(error, "Could not download expenses"));
    }
  }

  if (list.isLoading && !list.data) {
    return <Text className="text-sm text-muted">Loading expenses</Text>;
  }

  return (
    <Box className="mx-auto max-w-[1680px]">
      {canCreate ? (
        <PageActions>
          <Button type="button" variant="secondary" onClick={() => setCounting(true)}>
            Opening cash
          </Button>
          <Button type="button" onClick={() => setCreating(true)}>
            <IconPlus size={16} /> Create expense
          </Button>
        </PageActions>
      ) : null}
      <StatStrip
        items={[
          { label: "Expenses", value: String(summary?.count ?? 0) },
          { label: "Total spend", value: inr(summary?.total ?? "0.00") },
          { label: "GST (ITC eligible)", value: inr(summary?.gst ?? "0.00") },
        ]}
      />
      <FilterBar label="Expense filters">
        <SearchField
          label="Search expenses"
          placeholder="Search expense, party…"
          value={register.q}
          onChange={(value) => register.setQuery({ q: value })}
        />
        <DateRangePicker
          value={preset}
          from={register.from || range.from}
          to={register.to || range.to}
          choices={EXPENSE_PRESETS.map((item) =>
            item.key === "custom" ? item : { ...item, ...expenseRange(item.key, today) },
          )}
          onChoice={(next) => choosePreset(next as ExpensePreset)}
          onFrom={(value) => register.setQuery({ preset: "custom", from: value })}
          onTo={(value) => register.setQuery({ preset: "custom", to: value })}
        />
        <FilterSelect
          aria-label="Expense category"
          value={category}
          onChange={(event) =>
            register.setQuery({
              category: event.target.value === "all" ? null : event.target.value,
            })
          }
          className="min-w-[220px]"
        >
          <option value="all">All expense categories</option>
          {categories.map((item) => (
            <option key={item} value={item}>
              {item}
            </option>
          ))}
        </FilterSelect>
      </FilterBar>
      {list.isError ? (
        <Text className="mb-3 text-13 text-rose">
          {problemMessage(list.error, "Could not load expenses")}
        </Text>
      ) : null}
      <DataTable
        rows={rows}
        rowKey={(row) => row.number}
        empty="No expenses match the current filter."
        footer={
          (summary?.count ?? 0) > 0 ? (
            <tr>
              <td
                colSpan={6}
                className="border-t-2 border-t-line-2 bg-wash-2 px-3.5 py-[11px] font-extrabold"
              >
                Total · {summary?.count} expenses
              </td>
              <td className="border-t-2 border-t-line-2 bg-wash-2 px-3.5 py-[11px] text-right font-extrabold whitespace-nowrap tabular-nums">
                {inr(summary?.total ?? "0.00")}
              </td>
              {canCreate ? <td className="border-t-2 border-t-line-2 bg-wash-2" /> : null}
            </tr>
          ) : null
        }
        columns={[
          {
            key: "date",
            header: "Date",
            cellClassName: "whitespace-nowrap",
            render: (row) => expenseDate(row.spentOn),
          },
          {
            key: "number",
            header: "Expense No.",
            cellClassName: "font-bold",
            render: (row) => row.number,
          },
          {
            key: "party",
            header: "Party Name",
            render: (row) => (
              <NameCell
                title={displayPartyName(row.party)}
                subtitle={
                  row.voidReason ? (
                    <span className="block max-w-[18rem] truncate" title={row.voidReason}>
                      Voided · {row.voidReason}
                    </span>
                  ) : row.note ? (
                    <span className="block max-w-[18rem] truncate" title={row.note}>
                      {row.note}
                    </span>
                  ) : undefined
                }
              />
            ),
          },
          {
            key: "category",
            header: "Category",
            render: (row) => <TonePill tone={hashTone(row.category)}>{row.category}</TonePill>,
          },
          {
            key: "payment",
            header: "Payment",
            render: (row) => (
              <TonePill
                tone={
                  row.paymentMode === "cash"
                    ? "gray"
                    : row.paymentMode === "upi" || row.paymentMode === "card"
                      ? "blue"
                      : "teal"
                }
              >
                {payLabel(row.paymentMode)}
              </TonePill>
            ),
          },
          {
            key: "gst",
            header: "GST",
            align: "right",
            cellClassName: "whitespace-nowrap tabular-nums",
            render: (row) => `${row.gst}%`,
          },
          {
            key: "amount",
            header: "Amount",
            align: "right",
            cellClassName: "font-extrabold whitespace-nowrap tabular-nums",
            render: (row) =>
              row.voidReason ? (
                <span className="text-muted line-through">{inr(row.amount)}</span>
              ) : (
                inr(row.amount)
              ),
          },
          ...(canCreate
            ? [
                {
                  key: "actions",
                  header: "",
                  align: "right" as const,
                  render: (row: ExpenseRow) =>
                    row.voidReason ? null : (
                      <Button
                        type="button"
                        variant="ghost"
                        size="sm"
                        aria-label={`Void ${row.number}`}
                        onClick={() => {
                          setError(null);
                          setVoiding(row.number);
                        }}
                      >
                        Void
                      </Button>
                    ),
                },
              ]
            : []),
        ]}
      />
      <PageBar
        page={list.data?.page ?? register.page}
        size={list.data?.size ?? 25}
        total={list.data?.total ?? 0}
        onPage={(next) => register.setQuery({ page: next })}
      />
      {(summary?.count ?? 0) > 0 ? (
        <Stack direction="row" align="center" className="mt-3.5 gap-2">
          <Text className="flex-1 text-13 text-muted">Download the filtered expense register</Text>
          <Button type="button" variant="ghost" onClick={() => void downloadPdf()}>
            PDF
          </Button>
        </Stack>
      ) : null}
      {error ? <Text className="mt-2 text-13 text-rose">{error}</Text> : null}
      {creating ? (
        <ExpenseDialog
          today={today}
          categories={categories}
          saving={createState.isLoading}
          error={error}
          onClose={() => {
            setError(null);
            setCreating(false);
          }}
          onSave={async (draft, key) => {
            setError(null);
            const result = await dispatch(createExpenseRequest({ ...draft, key }));
            const fault = actionError(result, "Could not record the expense");
            if (fault) setError(fault);
            else setCreating(false);
          }}
        />
      ) : null}
      {counting ? (
        <OpeningCashDialog
          today={today}
          saving={createState.isLoading}
          error={error}
          onClose={() => {
            setError(null);
            setCounting(false);
          }}
          onSave={async (body) => {
            setError(null);
            const result = await dispatch(saveOpeningCashRequest(body));
            const fault = actionError(result, "Could not save the opening cash");
            if (fault) setError(fault);
            else setCounting(false);
          }}
        />
      ) : null}
      {voiding ? (
        <ReasonDialog
          title={`Void ${voiding}`}
          body="The expense stays in the list and is left out of the totals. This cannot be undone."
          action="Void expense"
          saving={createState.isLoading}
          error={error}
          onClose={() => {
            setError(null);
            setVoiding(null);
          }}
          onConfirm={async (reason) => {
            setError(null);
            const result = await dispatch(voidExpenseRequest({ number: voiding, reason }));
            const fault = actionError(result, "Could not void the expense");
            if (fault) setError(fault);
            else setVoiding(null);
          }}
        />
      ) : null}
    </Box>
  );
}
