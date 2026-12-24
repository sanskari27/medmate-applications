import type { Right } from "../api.types/api.types";

export type FieldRow = {
  label: string;
  value: string;
  dateTime?: string;
  /** Shows only the end of the value. A person with the right can fetch the field in full. */
  masked?: { field: string; right: Right };
};

export type FieldSection = {
  title: string;
  rows: FieldRow[];
};
