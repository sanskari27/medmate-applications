# 20 Communications

Needs: [02](02-audit-log.md).

## Outcome

Important messages arrive, and staff can see if they did not. When SMS fails, people can still sign in or are told what happens. MedMate can speak to all shops, riders or customers at once.

## Use cases

| Who | When | Why |
|---|---|---|
| Compliance | A shop says "I never got the decision" | See the message and its result, and send it again |
| Admin | Sign-in codes stop arriving | Know within minutes, and switch to the second way |
| Support | Heavy rain | Tell riders and customers of one area |
| Admin | A recall | Reach all shops now |
| Sales | A festival | Send an offer to customers who agreed |

## Today

| Channel | State |
|---|---|
| Email | Not sent. The only sender writes the subject to the log (D38 in [00](00-current-state.md)) |
| SMS | Used for sign-in codes. Without a key, the code stays in memory (`R/application.properties:75`) |
| Push | Sent through Firebase, if its key is set (`R/application.properties:70`). iPhone apps do not register for it yet |
| Message box | In the pharmacy console (`M/V36__pharmacy_notification.sql:2`) |

There is no record of what was sent or what failed. Staff cannot write a message to a group.

If SMS fails, customers, riders and staff cannot sign in. Pharmacies with a PIN can.

## Screens and data

| Screen | Shows |
|---|---|
| Send log | Time, receiver (masked), channel, type, state, error. Search by phone or record |
| Channel health | For SMS, email and push: sent, failed, share in the last 15 minutes and 24 hours, last success |
| Announcements | Text, group, area, dates, reached, state |
| Templates | Fixed texts with their fields, and who changed them |

## Actions

| Id | Action | Who | Allowed when | Effect | Reason | Second person | Audit | Priority |
|---|---|---|---|---|---|---|---|---|
| COM-1 | Send emails for decisions | System | A decision of [07](07-pharmacy-lifecycle.md) | A real email with the text of the preview | none | No | `message.sent`, as a system row | P0 |
| COM-2 | Watch the SMS sender | System | Every minute | An alert when more than 20% of at least 10 messages fail in 15 minutes, or no code was used in 30 minutes in service hours | none | No | `channel.alert`, as a system row | P0 |
| COM-3 | Switch to the second SMS provider | Admin | It is set up | New codes go there | text | No, urgent | `channel.switch` | P1 |
| COM-4 | Send a failed message again | Support | Not a sign-in code | A new row that points to the first | none | No | `message.resend` | P1 |
| COM-5 | Write a service announcement | Support | Outage, weather, safety | Shown in the app and console, with push if chosen | text | When it goes to more than one area | `announcement.send` | P1 |
| COM-6 | End an announcement | Support | Active | It disappears | none | No | `announcement.end` | P1 |
| COM-7 | Send a campaign | Sales | Only customers with consent for offers | Push, in small groups | text | Always | `campaign.send` | P2 |
| COM-8 | Stop a campaign | Sales | It runs | No further messages | none | No | `campaign.stop` | P2 |
| COM-9 | Change a template | Admin | Any time | New messages use it. A preview is required | text | No | `template.change` | P2 |

## Rules

1. **Three kinds of message.**

   | Kind | Examples | Consent |
   |---|---|---|
   | Needed | Sign-in code, order state, recall, decision | Not asked |
   | Service | Outage, weather | Not asked. Used rarely |
   | Offers | Coupons, campaigns | Only with the consent for offers. It can be taken back in the message |

2. The log keeps type and result, not the text of a personal message. Never a sign-in or delivery code.
3. No message contains the name of a medicine or an illness. A phone screen can be seen by others.
4. Offers go out between 9:00 and 20:00, at most two per customer and week.
5. An announcement has an end date, at most 14 days ahead.
6. SMS texts in India need templates that are registered with the operators. To confirm with the SMS provider, before a text is changed.

### When SMS is down

1. The alert goes to admins by email and push, not by SMS.
2. Admin switches to the second provider, or, if there is none, puts a notice on the sign-in screens of all apps by COM-5.
3. Admins sign in with a recovery code of ACC-13 in [01](01-access-and-roles.md). It replaces the SMS code. The authenticator does not help here, because it is asked after the SMS code. Other staff stay signed in, or wait.
4. Pharmacies sign in with the PIN.
5. People who are signed in stay signed in. Do not end sessions during an outage.
6. The delivery code is shown in the customer's app and does not need SMS.

**P0 for launch:** COM-1 in the first step of the build order, COM-2, and this list on paper with the phone number of the SMS provider.

## States

Message: `waiting` → `sent` → `delivered`, if the provider says so, or `failed`.

Announcement and campaign: `draft` → `waiting` → `active` → `ended` or `stopped`.

## Failure cases

| Case | Behaviour |
|---|---|
| The email sender is down | The decision is saved, and the email is tried again for 24 hours. Then support gets a task to call |
| A phone changed its owner | The provider or the person tells us. Support ends the sessions |
| Nobody uses codes because it is night | The rule counts only in service hours, and only if codes were sent |
| A campaign has a mistake | Stop it. Messages that were sent cannot be taken back, so a second message is written |

## Server and data

- Staff and admin accounts have no email address today. ACC-14 in [01](01-access-and-roles.md) adds it.
- A real sender behind the present interface (`S/application/identity/ports/MailSender.java:1`). Save messages in the same transaction as the decision, and send them after it.
- A table for the send log. Delete rows after 180 days.
- The push interface has no group for staff (`S/domain/notifications/Audience.java:3`). Alerts to staff need email first, and push later.
- An address field for announcements in all four apps. The apps must ask for it, so an app release is needed.
- Pharmacy campaigns and reminders are stored in the console but never sent. Either send them through this, or remove the buttons. See the [audit](../audits/2026-12-23-pharmacy-crm-server.md), section 3.

## Acceptance criteria

- **AC-1** Given an application is rejected, then an email leaves the server within 5 minutes, and its text equals the preview.
- **AC-2** Given the SMS provider answers with errors, when 3 of 10 codes fail, then admins have an alert by email.
- **AC-3** Given support searches a phone number in the send log, then the last messages with their state appear, without a code.
- **AC-4** Given a customer without consent for offers, when a campaign is sent, then no message goes to this customer.
- **AC-5** Given an announcement for pincode 560034, then a customer with an address in 560001 does not see it.
- **AC-6** Given an email fails for 24 hours, then support has a task with the phone number of the owner.
- **AC-7** Given a campaign is stopped after 100 of 500 messages, then no further one is sent, and the page shows 100.

## From the old modules

Taken: announcements with group and dates (11). Changed: they are delivered. The old plan stored them only.

## Out of scope

WhatsApp, automatic series of messages, messages between customers and shops.

## Assumptions

- One email service and one SMS provider at launch.

## Open questions

- Will there be a second SMS provider?
- Which email address do messages come from?
