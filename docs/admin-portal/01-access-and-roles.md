# 01 Access and roles

Needs: nothing. Build this first.

## Outcome

Each person can do their whole job in their own login, and nothing more. The owner can see who has access and remove it within a minute, including another admin.

## Use cases

| Who | When | Why |
|---|---|---|
| Finance | Every day | Pay pharmacies and settle rider cash without borrowing an admin login |
| Sales | Every day | Work the leads |
| Admin | A staff member leaves or a phone is lost | End access at once, and move their open work to somebody else |
| Admin | A second founder joins | Add an admin without the bootstrap token |
| Compliance | Every three months | Check that each person still needs their access |

## Today

- Five roles exist (`S/domain/identity/StaffRules.java:10`). Rights are separate checks spread over the features.
- A staff account can be disabled, and it works on the next request (`S/infrastructure/security/JwtAuthenticationFilter.java:92`).
- Admin accounts are missing from the staff list and cannot be disabled (`S/application/identity/StaffService.java:67`, `S/application/identity/StaffService.java:289`).
- A new admin needs the bootstrap token, which must be removed after the first use (`S/application/identity/AuthService.java:296`).
- Staff sign in with an SMS code only. A session lasts up to 30 days (`R/application.properties:35`). There is no list of devices.
- Finance cannot open money screens and sales cannot open leads (D1, D2 in [00](00-current-state.md)).
- Every role can read trading totals and documents of all pharmacies (D5, D6).

## Screens and data

| Screen | Shows |
|---|---|
| Staff | Staff **and admins**: name, phone (masked), roles, state, last sign-in, created by |
| Person | Roles with a plain list of what each allows, open work assigned to them, devices, their audit rows |
| Role guide | Read-only table of roles and rights, generated from the same map the server uses |
| Access review (P1) | Every person, last sign-in, roles, "keep" or "change", signed by an admin |

## Actions

| Id | Action | Who | Allowed when | Effect | Reason | Second person | Audit | Priority |
|---|---|---|---|---|---|---|---|---|
| ACC-1 | Use the new rights for finance, sales, compliance and pharmacist | Admin | Release of the role map | Server and menu follow the matrix in the README | none | No | `access.map_change` | P0 |
| ACC-2 | Add a staff member | Admin | The phone is not used by staff or an admin. An email address is required | Account and roles are created. All admins get an email with who did it, for whom and which roles | none | No | `staff.create` | P0 |
| ACC-3 | Change roles | Admin | Not on yourself | Takes effect on the next request. Old and new roles are logged. All admins get an email when a role is added | text | No | `staff.roles` | P0 |
| ACC-4 | Disable a person | Admin | Not yourself, not the last active admin | All sessions end. Open work is listed and must be moved or returned to the queue | code | No | `staff.disable` | P0 |
| ACC-5 | Enable a person | Admin | The person is disabled | They can sign in again. Old sessions stay ended. All admins get an email | text | Always for an admin, because no single person creates one | `staff.enable`, `admin.enable` | P0 |
| ACC-6 | Add an admin | Admin | The phone is not used by staff or an admin. An email address is required | The account is created after approval | text | Always | `admin.create` | P0 |
| ACC-7 | Remove an admin | Admin | At least one other active admin stays | As ACC-4 | code | Always, but see "Urgent removal". Not for an admin who never signed in | `admin.disable` | P0 |
| ACC-8 | End all sessions of a person | Admin | Any time | Refresh sessions end now. An access token that is already issued stops at the next request. For another admin: the recovery codes of that admin end too, all admins get an email, and one admin can do it to the same admin twice within 24 hours | text | No | `staff.sessions_end` | P0 |
| ACC-9 | Set up a second sign-in factor | Everyone, for themselves | Signed in | An authenticator code is needed after the SMS code | none | No | `staff.factor_set` | P1 |
| ACC-10 | Reset another person's second factor | Admin | Identity checked by a call | The person must set it up again at the next sign-in | text | For an admin account | `staff.factor_reset` | P1 |
| ACC-11 | Complete the access review | Admin | Every three months | A signed list is saved. A person who is not confirmed gets a task | none | No | `access.review` | P1 |
| ACC-12 | Record a pharmacist's registration | Admin | The person has the `pharmacist` role | Number, council, valid until, and proof. Needed for each decision in [11](11-clinical-review.md) | none | No | `staff.registration` | P0 |
| ACC-13 | Create recovery codes | Admin, for themselves | Signed in | Ten codes for one use each, shown once. A code replaces the SMS code. Each use sends an alert to all admins. New codes end the old ones. All admins get an email when codes are created. "End all sessions" of another admin also ends the codes of that admin | none | No | `admin.recovery_codes` | P0 |
| ACC-14 | Add or change the email address for alerts | Everyone, for themselves | Signed in | A message to the new address must be confirmed. The old address is told | none | No | `staff.email_set` | P0 |

## Rules

1. The server holds one map from role to right. Every feature asks that map. The menu asks the same map, so the menu and the server cannot differ.
2. An answer contains only the fields that the role can read. For example, support opens a pharmacy and gets no PAN, no GSTIN, no documents and no trading totals.
3. A person cannot change their own roles, disable themselves or approve their own request. **An admin also does not approve a request of an account that this admin added or enabled, or whose roles this admin changed, in the last 7 days.** Another admin does it. The page says why, who can decide and from when. See "One admin only" for the exception.
4. The last active admin cannot be disabled.
5. **Urgent removal.** An admin can suspend another admin alone, at once, for 24 hours. All admins, including the suspended one, get an alert by phone and email. With three or more admins, another admin must confirm within that time, or access returns. With two admins nobody in the portal is left to confirm. Access then returns after 24 hours, unless the person who controls the server confirms the removal. The same admin cannot suspend the same person again within 7 days. The admin who suspended may end it early, with a reason and an email to all admins, and the 7 days go on. Nobody else can end it early in the portal. This stops one admin from taking over alone. The steps for an emergency are in [EMERGENCY.md](EMERGENCY.md).
6. An account that is disabled keeps its name on old records.
7. Metrics and the API description are open to any signed-in staff account (`S/infrastructure/security/SecurityConfig.java:70`). Limit them to admin.

### One admin only

A business with one admin cannot get a second approval. In that case an action that needs one waits 24 hours, an alert goes to the admin's phone and email, and the audit row carries the mark `single_admin`. The action can be cancelled during the wait. The exception ends by itself when a second admin is active. An admin who was added and never signed in is not active. With the first sign-in, a request that waits loses its automatic run and waits for the new admin. **A suspended admin still counts as an admin**, so suspending a colleague never starts this exception. Requests that need a second person wait until the suspension ends, and the page of the request says when that is.

The 7 days of rule 3 become 24 hours only when no other admin exists. An admin who was added and never signed in does not exist for this rule, and a suspended one does. So "add an account, wait a day, suspend the other admin, approve" is refused. The admin who asked does not count as another admin either, because nobody approves the own request. Pausing, locking, suspending and blocking never wait.

## States of a person

`invited` (never signed in), `active`, `suspended` (24-hour urgent removal), `disabled`.

## Failure cases

| Case | Behaviour |
|---|---|
| A disabled person has open support cases | The cases go back to the waiting queue, and the alert list names them |
| A person holds two roles and one is removed | Only the rights of that role end |
| SMS is down | An admin uses a recovery code (ACC-13) in place of the SMS code. See [20](20-communications.md) |
| Two admins disable each other at the same moment | The rows are locked in id order. The second request finds that it would leave no admin, and is refused |
| An admin adds an account, waits a day, suspends the other admin and approves the request of that account | Refused. The page names the other admin and the time when the suspension ends |
| One admin adds an account, the other one gives it a role, and it asks for something within 7 days | Neither can approve it. The page says so and names the way out: reject it, ask for the same thing personally, and the other admin approves |
| An admin ends the sessions of another admin again and again | After two times within 24 hours it is refused, and the answer names "Suspend now". The person who was hit can get a new SMS code each time |

## Server and data

- Replace the separate checks (`S/domain/identity/AccessPolicy.java:28` and similar) with one map from role to right. No table and no editor.
- Split the pharmacy answer into basic, tax and documents, and trading.
- Store the time of the last sign-in on the account, and device name and created time on the session. Sessions have no created time today.
- Store a second-factor secret, encrypted with the existing data key. Store recovery codes only as one-way codes.
- Add an email address to staff and admin accounts. They have none today, so alerts cannot reach them. Existing accounts add it with ACC-14.
- The bootstrap route must enable a disabled admin again. Today it finds the account and changes nothing (`S/application/identity/AuthService.java:301`), so it cannot rescue a locked-out business. It writes an audit row.

## Acceptance criteria

- **AC-1** Given a finance account, when it opens Payouts, then the list loads. When it opens Applications, then the server answers 403.
- **AC-2** Given a sales account, when it opens Leads, then the list loads.
- **AC-3** Given a support account, when it asks the server for a pharmacy, then the answer has no PAN, GSTIN, document link or sales figure.
- **AC-4** Given a compliance account, when it tries to mark a payout as paid, then the server answers 403.
- **AC-5** Given two active admins, when one disables the other and the action is confirmed, then the next request of the disabled admin is refused.
- **AC-6** Given one active admin, when anyone tries to disable that account, then it is refused and the message names the reason.
- **AC-7** Given a staff member with three open cases, when they are disabled, then the three cases are in the waiting queue.
- **AC-8** Given a menu item, when the role map gives no right to it, then the item is absent and its route answers 403.
- **AC-9** Given one active admin, when that admin adds a second admin, then the account becomes active after 24 hours and the audit row has the mark `single_admin`.
- **AC-10** Given two admins, when one suspends the other, then `single_admin` does not start, and after 24 hours without a confirmation the other can sign in again.
- **AC-11** Given the only admin is disabled, when the bootstrap route is used with the right token, then that admin can sign in.
- **AC-12** Given SMS is down, when an admin enters an unused recovery code, then they are signed in, all admins get an alert, and the code does not work again.

## From the old modules

Taken: finance check (README), staff list with last sign-in if stored (11). Changed: finance gets full screens, not only a section on Home.

## Out of scope

Custom roles, single sign-on, rights per city.

## Assumptions

- Two people can approve at launch (Q2).
- An authenticator app is acceptable to staff.

## Open questions

- Which two people are the admins?
- May one person hold both finance and compliance? The default is yes in a small team, but then that person can never approve money that they prepared.
