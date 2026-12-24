# 21 Settings and switches

Needs: [02](02-audit-log.md), [03](03-approvals-and-corrections.md).

## Outcome

Admin can stop a part of the business in seconds, and change business values without a developer. Each change has a limit, a start time and a history, and never changes an order that is already placed.

## Use cases

| Who | When | Why |
|---|---|---|
| Admin | A serious fault at 9 p.m. | Stop new orders now, and tell customers why |
| Support | Flood in Bellandur | Stop new orders in these pincodes |
| Admin | Costs are too high | Raise the fee for fast delivery from Monday |
| Admin | Too few riders | Widen the search radius for riders |
| Admin | "Who changed the fee?" | See the history, and go back |

## Today

No setting has a screen, except the pay rates of riders. Values are in the server's settings file or in the code, and a change needs a release.

## Pause switches (P0)

| Switch | When it is off | What goes on |
|---|---|---|
| `online_orders` | Checkout refuses with a fixed sentence. The app shows a notice | Orders that exist, counter billing, sign-in |
| `online_orders_area` | The same, for a list of pincodes | Other areas |
| `instant_delivery` | Only normal delivery is offered | Everything else |
| `prescription_upload` | No new uploads | Reviews that wait |
| `coupons` | No coupon at preview, cart **and** checkout | Orders with a coupon |
| `pharmacy_applications` | No new application | Reviews that wait |
| `rider_applications` | No new rider | Riders who exist |
| `rider_cashouts` | No new request | Requests that wait |

A switch takes effect within 10 seconds. It has a reason, a person, and a planned time to check it again.

## Values

| Value | Today | Where | Range | Who approves | Priority |
|---|---|---|---|---|---|
| Handling fee | ₹5 | `R/application.properties:63` | ₹0–50 | Second person | P1 |
| Platform fee | ₹10 | `R/application.properties:64` | ₹0–50 | Second person | P1 |
| Fee for cash on delivery | ₹0 | `R/application.properties:66` | ₹0–100 | Second person | P1 |
| Fee for fast delivery | ₹25 | `R/application.properties:67` | ₹0–200 | Second person | P1 |
| Fee for normal delivery | ₹0, in code | `S/application/cart/CartQuote.java:200` | ₹0–200 | Second person | P1 |
| Commission, default | 0% | `R/application.properties:92` | 0–40% | Second person | P1 |
| Highest cash order | ₹5,000 | `R/application.properties:86` | ₹500–20,000 | Second person | P1 |
| Highest cash a rider may hold | ₹5,000, the same value | `R/application.properties:86` | ₹500–20,000 | Second person | P1 |
| Open orders per customer | 3 | `R/application.properties:93` | 1–10 | No | P1 |
| Time to accept an order | 2 hours | `R/application.properties:96` | 10 minutes–4 hours | No | P1 |
| Time for a prescription | 24 hours | `R/application.properties:95` | 1–48 hours | No | P1 |
| Search radius for riders, near and wide | 8 and 15 km | `R/application.properties:81` | 1–30 km | No | P1 |
| Time for a rider to answer | 45 seconds | `R/application.properties:83` | 20–120 seconds | No | P1 |
| Riders asked at once | 8 | `R/application.properties:84` | 1–20 | No | P1 |
| Limit for a stuck order | 30 minutes, in code | `S/domain/orders/OrderRules.java:487` | 10–120 minutes | No | P1 |
| Radius for shops | 40 km, in code | `S/domain/customer/ShopRules.java:12` | 1–40 km | No | P1 |
| Reward per order | ₹15, in code | `S/domain/customer/WalletRules.java:9` | ₹0–100 | Second person | P2 |
| Reward for a referral | ₹100, in code | `S/domain/customer/WalletRules.java:10` | ₹0–500 | Second person | P2 |
| Service area | `560xxx`, in code | `S/domain/customer/AddressRules.java:38` | List of pincodes | Second person | P2 |
| Limits of this document set | Limit for approvals, goodwill, late deposit, alerts | [03](03-approvals-and-corrections.md), [09](09-customers.md), [13](13-rider-cash.md), [04](04-workspace.md) | Per value | Second person for money | P1 |

Two values share one entry today: the highest cash order and the highest cash that a rider may hold. Split them before a screen exists.

### Not on the screen

Rules for sign-in codes, PIN and sessions (`S/domain/identity/AuthRules.java:9`), keys, passwords, database settings, and the switch for online payment. A wrong value there locks everybody out or opens a hole. They stay with the developers.

## Actions

| Id | Action | Who | Allowed when | Effect | Reason | Second person | Audit | Priority |
|---|---|---|---|---|---|---|---|---|
| SET-1 | Turn a pause switch off or on | Admin | Any time | Within 10 seconds, with a notice in the apps | code | No, urgent | `switch.change` | P0 |
| SET-2 | Pause an area | Support | At most 24 hours. Longer needs an admin | As the switch for areas | code | No, urgent | `switch.area` | P0 |
| SET-3 | Change a value | Admin | Within the range | From the start time. The dialog shows an example with the old and new price | text | See the table | `setting.change` | P1 |
| SET-4 | Withdraw a planned change | Admin | Not started | The present value stays | none | No | `setting.withdraw` | P1 |
| SET-5 | Go back to an earlier value | Admin | A history exists | A new change with the old value | text | As SET-3 | `setting.change` | P1 |

## Rules

1. **Orders keep their price.** An order stores its fees when it is placed. A change of a fee while a customer is at checkout gives the message that exists today, "The cart total changed" (`S/domain/orders/OrderRules.java:52`).
2. **Money values start in the future**, at least one hour ahead, so that a mistake can be withdrawn.
3. A value outside the range is refused by the server, not only by the page.
4. **If settings cannot be read**, the server uses the last known values. If it has none, it uses the values of the release.
5. A switch that is off for more than its planned time raises an alert.
6. **App texts.** Some apps contain fixed texts, such as the reward amounts and the pincodes. A value of this kind can be changed only after an app version reads it from the server. This is why these are P2.
7. The database itself checks pincodes and reward amounts (`M/V16__customer.sql:71`, `M/V43__order_money.sql:9`). Change those checks first, or saving fails.

## Failure cases

| Case | Behaviour |
|---|---|
| Two admins change the same value | The second sees the change of the first, and must confirm |
| A switch is off and nobody remembers | Alert, and a red line on every page of the portal: "New orders are paused since 21:04" |
| A fee change was a mistake | SET-5. For orders placed in between, finance decides on refunds in [06](06-refunds-and-disputes.md) |

## Server and data

- One table for values with key, value, start time, person and approval. One row per change, so the history is complete.
- Read values from memory and refresh them every 10 seconds. Dispatch values are loaded only at the start today.
- Check the pause for orders in checkout itself, not only in the app.
- The list of keys, types and ranges is in code. Admin cannot create a key.

## Acceptance criteria

- **AC-1** Given `online_orders` is off, when a customer checks out 10 seconds later, then the server refuses with the fixed sentence, and a shop can still bill at the counter.
- **AC-2** Given 560103 is paused, then an order to 560103 is refused and one to 560034 works.
- **AC-3** Given coupons are off, when a customer has a coupon in the cart, then checkout does not use it and shows the new total first.
- **AC-4** Given the platform fee changes from ₹10 to ₹12 on Monday 06:00, then an order placed on Sunday still shows ₹10 on Tuesday.
- **AC-5** Given a commission of 60%, when the request is sent directly to the server, then it is refused.
- **AC-6** Given a money value is changed by one admin, then it has no effect before a second person approves.
- **AC-7** Given the settings table cannot be read, then checkout works with the last known values.
- **AC-8** Given support pauses an area for 48 hours, then the server refuses, and names 24 hours as the limit.

## From the old modules

Taken: the switches for applications, riders and coupons (11). Changed: the coupon switch covers checkout, and a switch for all orders exists. The publish switch is dropped, because sections can be unpublished one by one.

## Out of scope

Different values per shop, except the commission in [12](12-payouts.md). Tests with two prices. Fees that change by hour or weather.

## Assumptions

- The ranges are proposals.

## Open questions

- Is delivery free? The app says so, but fast delivery costs ₹25 in the settings.
