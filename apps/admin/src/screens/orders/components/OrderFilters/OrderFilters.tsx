import { useState } from "react";
import { Button, Field, Input } from "@medmate/ui";
import { FilterSelect, SearchField } from "@/components/molecules/Filters";
import {
  DELIVERY_TYPES,
  deliveryLabel,
  ORDER_SORTS,
  PAYMENT_METHODS,
  PAYMENT_STATUSES,
  paymentLabel,
  PRESCRIPTION_FILTERS,
  prescriptionFilterLabel,
  sortLabel,
  statusLabel,
} from "@/libs/utils/orders/model";
import { NO_FILTERS, type OrderView } from "./orderView";

const FEW = [
  "paymentMethod",
  "paymentStatus",
  "deliveryType",
  "prescription",
  "from",
  "to",
] as const;

function choices<Value extends string>(
  any: string,
  values: readonly Value[],
  label: (value: Value) => string,
) {
  return [["", any], ...values.map((value) => [value, label(value)] as const)] as const;
}

export function OrderFilters({ view }: { view: OrderView }) {
  const { filters, set } = view;
  const used = FEW.filter((key) => filters[key] !== NO_FILTERS[key]).length;
  const [open, setOpen] = useState(used > 0);
  return (
    <>
      <SearchField
        label="Search orders"
        hint="Order id, phone, name, coupon, pharmacy"
        value={filters.q}
        onSearch={(q) => set({ q })}
      />
      <FilterSelect
        label="Sort orders"
        value={filters.sort}
        options={ORDER_SORTS.map((value) => [value, sortLabel(value)] as const)}
        onChange={(sort) => set({ sort })}
      />
      <Button
        type="button"
        variant="line"
        className="h-9 self-end"
        aria-expanded={open}
        onClick={() => setOpen(!open)}
      >
        {used > 0 ? `More filters (${used})` : "More filters"}
      </Button>
      {open ? (
        <div className="order-1 flex w-full flex-wrap gap-3">
          <FilterSelect
            label="Payment"
            value={filters.paymentMethod}
            options={choices("Any method", PAYMENT_METHODS, paymentLabel)}
            onChange={(paymentMethod) => set({ paymentMethod })}
          />
          <FilterSelect
            label="Payment status"
            value={filters.paymentStatus}
            options={choices("Any status", PAYMENT_STATUSES, statusLabel)}
            onChange={(paymentStatus) => set({ paymentStatus })}
          />
          <FilterSelect
            label="Delivery"
            value={filters.deliveryType}
            options={choices("Any delivery", DELIVERY_TYPES, deliveryLabel)}
            onChange={(deliveryType) => set({ deliveryType })}
          />
          <FilterSelect
            label="Prescription"
            value={filters.prescription}
            options={PRESCRIPTION_FILTERS.map(
              (value) => [value, prescriptionFilterLabel(value)] as const,
            )}
            onChange={(prescription) => set({ prescription })}
          />
          <Field label="From" htmlFor="order-from" gap="tight">
            <Input
              id="order-from"
              type="datetime-local"
              className="h-9 w-auto py-0"
              value={filters.from}
              onChange={(event) => set({ from: event.target.value })}
            />
          </Field>
          <Field label="To" htmlFor="order-to" gap="tight">
            <Input
              id="order-to"
              type="datetime-local"
              className="h-9 w-auto py-0"
              value={filters.to}
              onChange={(event) => set({ to: event.target.value })}
            />
          </Field>
        </div>
      ) : null}
    </>
  );
}
