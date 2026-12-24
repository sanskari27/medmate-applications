import type { ChannelHealth, ChannelKey, ChannelState, MessageState } from "@/libs/types/messages";
import type { Tone } from "@/libs/types/tone";
import { codeLabel } from "@/libs/utils/codeLabel";
import { displayDateTime } from "@/libs/utils/dateUtils";

const CARE = "care";

export const MESSAGE_TYPES: Record<string, string> = {
  [CARE]: "Care message",
  sign_in_code: "Sign-in code",
  sign_up_code: "Sign-up code",
  pin_reset_code: "PIN reset code",
  application_received: "Application received",
  changes_received: "Changes received",
  application_moved_on: "Application moved on",
  application_approved: "Application approved",
  application_rejected: "Application rejected",
  changes_approved: "Changes approved",
  changes_rejected: "Changes rejected",
  email_code: "Email confirmation",
  email_changed: "Email address changed",
  channel_down: "Alert: SMS fails",
  channel_up: "Alert: SMS works again",
  approval_only_admin: "Alert: action of the only active admin",
  rider_bank_change: "Bank details changed",
  rider_cash: "Cash of a rider",
  rider_cashout: "Cash-out of a rider",
  rider_email_changed: "Email address changed",
  order: "Order update",
  order_available: "New delivery",
  rider_verification: "Rider decision",
  prescription: "Prescription decision",
  medicine_request: "Medicine request",
  staff_welcome: "Welcome to the team",
  recovery_code_used: "Alert: recovery code used",
  recovery_codes_created: "Alert: new recovery codes",
  admin_suspended: "Alert: admin suspended",
  admin_suspension_lifted: "Alert: suspension ended early",
  admin_sessions_ended: "Alert: sessions of an admin ended",
  staff_access: "Alert: access given to staff",
  admin_removed: "Access as an admin ended",
  admin_changed: "Alert: admin accounts changed",
};

export const CHANNELS: Record<ChannelKey, string> = { sms: "SMS", email: "Email", push: "Push" };

export const MESSAGE_STATES: Record<MessageState, { label: string; tone: Tone }> = {
  waiting: { label: "Waiting", tone: "warn" },
  sent: { label: "Sent", tone: "good" },
  failed: { label: "Failed", tone: "bad" },
};

export const CHANNEL_OPTIONS = [["", "All"], ...Object.entries(CHANNELS)] as const;

const CLINICAL = ["prescription", "medicine_request"];

/** Without a right on prescriptions, the server says only "care" for them. */
export function typeOptions(clinical: boolean): (readonly [string, string])[] {
  return [
    ["", "All"],
    ...Object.entries(MESSAGE_TYPES)
      .filter(([type]) => (clinical ? type !== CARE : !CLINICAL.includes(type)))
      .sort((a, b) => a[1].localeCompare(b[1])),
  ];
}

/** A shared address can name a type that this person sees only as "care". */
export function typeFilter(type: string, clinical: boolean): string {
  return !clinical && CLINICAL.includes(type) ? CARE : type;
}

export function messageTypeLabel(type: string): string {
  return MESSAGE_TYPES[type] ?? codeLabel(type);
}

/** What it means for people while a channel has no sender. */
const NOT_SET_UP: Record<ChannelKey, string> = {
  sms: "Nobody can sign in with a code",
  email: "Emails wait up to 24 hours and then fail",
  push: "The apps get no push messages",
};

const CHANNEL_STATES: Record<ChannelState, { label: string; tone: Tone }> = {
  not_set_up: { label: "Not set up", tone: "warn" },
  no_messages: { label: "No messages yet", tone: "quiet" },
  works: { label: "Works", tone: "good" },
  some_fail: { label: "Some fail", tone: "warn" },
  fails: { label: "Fails", tone: "bad" },
};

/** The state of a channel in words. The server decided it. */
export function channelStatus(health: ChannelHealth): { label: string; tone: Tone; note?: string } {
  const status = CHANNEL_STATES[health.state];
  if (health.state === "not_set_up") return { ...status, note: NOT_SET_UP[health.channel] };
  if (health.failingSince) {
    return { ...status, note: `Since ${displayDateTime(health.failingSince)}` };
  }
  if (health.stuck === 0) return status;
  const emails = health.stuck === 1 ? "1 email" : `${health.stuck} emails`;
  // An email that is stuck waits, so there is an oldest one.
  const since = displayDateTime(health.oldestWaitingAt!);
  return {
    ...status,
    note: `${emails} could not be sent yet, the oldest since ${since}. The system tries again.`,
  };
}
