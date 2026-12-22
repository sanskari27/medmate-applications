import type {
  PatientDetail,
  PatientList,
  PatientSegment,
  PatientSort,
} from "@/libs/utils/patientsUtils/model";
import { request, withQuery } from "@/services/http";

export type PatientQuery = {
  page: number;
  size?: number;
  q?: string;
  sort?: PatientSort;
  segment?: PatientSegment | string;
  credit?: string;
  rx?: string;
  chronic?: string;
  tier?: string;
  lastVisit?: string;
  minSpent?: string;
  maxSpent?: string;
  minOrders?: string;
  maxOrders?: string;
};

function patientParams(query: Omit<PatientQuery, "page"> & { page?: number }) {
  return {
    page: query.page,
    size: query.size,
    q: query.q,
    sort: query.sort,
    segment: query.segment && query.segment !== "all" ? query.segment : undefined,
    credit: query.credit,
    rx: query.rx,
    chronic: query.chronic,
    tier: query.tier,
    lastVisit: query.lastVisit,
    minSpent: query.minSpent,
    maxSpent: query.maxSpent,
    minOrders: query.minOrders,
    maxOrders: query.maxOrders,
  };
}

export function listPatients(query: PatientQuery) {
  return request<PatientList>(
    withQuery("/pharmacy/patients", { ...patientParams(query), size: query.size ?? 25 }),
  );
}

export function exportPatients(query: Omit<PatientQuery, "page">) {
  return request<string>(withQuery("/pharmacy/patients/export", patientParams(query)));
}

export function readPatient(phone: string) {
  return request<{ patient: PatientDetail }>(`/pharmacy/patients/${encodeURIComponent(phone)}`);
}

export function repayPatient(phone: string, body: unknown) {
  return request<{ repayment: { code: string } }>(
    `/pharmacy/patients/${encodeURIComponent(phone)}/repayments`,
    {
      method: "POST",
      body,
      headers: { "Idempotency-Key": crypto.randomUUID() },
    },
  );
}
