import type { CasePage, Faq, SupportCase, SupportMessage } from "@/libs/utils/support/model";
import { idle, type AsyncState } from "@/libs/types/asyncState";
export type SupportState = {
  faqs: AsyncState<Faq[]>;
  cases: AsyncState<CasePage | SupportCase[]>;
  detail: AsyncState<SupportCase>;
  createFaq: AsyncState<Faq>;
  updateFaq: AsyncState<Faq>;
  reorder: AsyncState<Faq[]>;
  send: AsyncState<SupportMessage>;
  claim: AsyncState<SupportCase>;
  resolve: AsyncState<SupportCase>;
};
export const supportInitialState: SupportState = {
  faqs: idle(),
  cases: idle(),
  detail: idle(),
  createFaq: idle(),
  updateFaq: idle(),
  reorder: idle(),
  send: idle(),
  claim: idle(),
  resolve: idle(),
};
