# 05 Order desk

Needs: [02](02-audit-log.md). Refund entries come from [06](06-refunds-and-disputes.md).

## Outcome

No order can get into a state that staff cannot end properly. Each way out handles the parcel, the stock, the cash, the rider and the messages.

## Use cases

| Who | When | Why |
|---|---|---|
| Support | A shop accepted and does not answer | End the order before the customer waits all evening |
| Support | A rider's scooter breaks down before pickup | Give the order to another rider, and not to the same one |
| Support | The rider's phone dies at the customer's door | Complete the delivery with the same checks |
| Support | A rider disappears with a parcel | Close the order, record the loss, help the customer |
| Support | A customer did not get the code | Send a new one to the customer |
| Admin | Heavy rain in one area | Cancel the affected orders with one reason |

## Today

Order states, in order: `PAYMENT_PENDING`, `PRESCRIPTION_PENDING`, `CONFIRMATION_PENDING`, `ASSIGNING_RIDER`, `RIDER_ASSIGNED`, `RIDER_ARRIVED_PHARMACY`, `RIDER_ON_THE_WAY`, `RIDER_ARRIVED_CUSTOMER`, `DELIVERED`, and `CANCELLED` (`S/domain/orders/OrderRules.java:20`).

Staff can cancel any open order, find another rider before pickup, and make a new code (`S/application/orders/AdminOrderService.java:216`). The defects are D13 to D20 in [00](00-current-state.md).

A normal delivery does all of this in one step: customer reward, payout to the pharmacy, rider's pay, daily bonus (`S/application/orders/RiderTripService.java:216`). Any staff action that ends an order must use the same step, not copy it.

## Screens and data

**List.** Adds to today's list: age in the present state, area, shop, rider, cash or paid, and the filters "stuck", "no rider", "silent shop", "parcel to return", "cash collected, not delivered".

**Order page.** Adds:

| Section | Shows |
|---|---|
| Timeline | State, time, how long it took, who did it, internal note |
| Parcel | Where it is: at the shop, with a rider, coming back, returned, lost, delivered. Photo |
| Rider | Name, phone, **last known location with its time**, cash held, earlier riders on this order |
| Offers | Which riders were asked, and who refused or did not answer |
| Money | What the customer pays, what was collected, refund state, payout state |
| Links | Customer, shop, rider, prescription, cases, bill number |

The delivery code is never shown to staff. The page shows only "not entered", "correct" or "locked after 5 wrong tries".

## Actions

| Id | Action | Who | Allowed when | Effect | Reason | Second person | Audit | Priority |
|---|---|---|---|---|---|---|---|---|
| ORD-1 | Cancel before pickup | Support | Any open state up to `RIDER_ARRIVED_PHARMACY` | Items go back to stock, coupon and credit go back, rider is free | code | No | `order.cancel` | P0 |
| ORD-2 | Cancel after pickup | Support | `RIDER_ON_THE_WAY` or `RIDER_ARRIVED_CUSTOMER` | The order ends. The parcel state becomes "coming back". Items are **not** back in stock yet | code | No | `order.cancel` | P0 |
| ORD-3 | Cancel after cash was collected | Support | Payment is `PAID` on a cash order | As ORD-2, and a refund entry is created in the same step. Refused until 06 exists | code | No, the refund has its own rule | `order.cancel` | P0 |
| ORD-4 | Confirm that the parcel is back | Support | The parcel is "coming back" | Items go back to stock, or are written off as damaged, per item | code per item | No | `order.parcel_returned` | P0 |
| ORD-5 | Record a lost parcel | Support | The parcel is with a rider or coming back | The order is cancelled, if it is still open. Items are written off. If cash was collected, a refund is created as in ORD-3. The shop is paid for its goods by PAY-8. The loss goes to 06 to decide who bears it | text | Above the limit | `order.parcel_lost` | P0 |
| ORD-6 | Find another rider | Support | Before pickup | The old rider is stored on the step and is not offered this order again | code | No | `order.reassign` | P0 |
| ORD-7 | Hand the parcel to another rider | Support | After pickup, before delivery | The new rider confirms with a photo. The first rider's part of the pay is decided by finance | code | No | `order.handover` | P1 |
| ORD-8 | Complete the delivery for the rider | Support | `RIDER_ON_THE_WAY` or `RIDER_ARRIVED_CUSTOMER` | See the rules below | text | When the customer cannot give the code | `order.complete` | P0 |
| ORD-9 | Send a new delivery code | Support | The order is open | The old code stops, tries are reset, and the new code goes to the customer only | code | No | `order.code_sent` | P0 |
| ORD-10 | Choose the rider | Support | `ASSIGNING_RIDER` | The offer goes to that rider first. The rider can still refuse | none | No | `order.rider_offer` | P1 |
| ORD-11 | Remind the shop or the rider | Support | It is their turn to act | Push and inbox message, at most once in 5 minutes | none | No | `order.remind` | P1 |
| ORD-12 | Give more time | Support | An expiry is near | Adds up to 2 hours, once per state | text | No | `order.extend` | P1 |
| ORD-13 | Correct the address or phone | Support | Before pickup, same service area | The rider's distance and pay are calculated again. The price for the customer does not change | text | No | `order.address` | P1 |
| ORD-14 | Cancel many orders | Admin | From a recall or an area pause | Runs ORD-1 to ORD-3 per order and shows each result | code | No | `order.cancel`, marked `bulk` | P1 |
| ORD-15 | Show the rider's last location | Support | The rider has an open order | Position and time. A position older than 10 minutes is marked as old | none | No | none, it is a view | P0 |

## Rules

1. **Two texts.** Staff choose a code and write an internal note. The customer sees only the fixed sentence for the code. Change the status note, which today carries the staff text to the customer.
2. **Messages.** Every action tells the people it affects:

   | Action | Customer | Shop | Rider |
   |---|---|---|---|
   | ORD-1 | Cancelled, with the fixed sentence | "Order cancelled. Keep the items." | "Order cancelled." |
   | ORD-2, ORD-3 | As above, plus the refund if there is one | "The parcel is coming back." | "Take the parcel back to the shop." |
   | ORD-5 | Cancelled, with the fixed sentence, plus the refund if there is one | "The parcel was lost. MedMate will settle the goods with you." | "The parcel is recorded as lost." |
   | ORD-6 | "We are finding another rider." | "Another rider will come." | "This order was given to someone else." |
   | ORD-9 | The new code | – | "Ask for the new code." |

3. **Completing a delivery (ORD-8).** Support calls the customer on the number of the order. The customer reads the code out and support types it. The server checks it like the rider's entry, with the same limit of 5 tries. Support also enters the cash that was handed over, and it must match the amount due. Then the normal delivery step runs, and the rider owes that cash. If the customer cannot give a code, support writes what the customer confirmed, and an admin approves.
4. **Stock after pickup.** Items on their way back are neither sold nor on the shelf. If nobody confirms the return within 24 hours, the order appears in the queue "Parcels that must come back".
5. **Returned medicine.** Whether medicine that left the shop can be sold again is for the shop's pharmacist. The default for medicine that needs cold storage is "damaged". To confirm with the pharmacist.
6. **Rider's pay on a cancelled trip.** After pickup, the rider keeps the pay for the trip if the cause was not theirs. Finance confirms it as a correction in [13](13-rider-cash.md).
7. **Silent shop.** An accepted order in which the shop does nothing for 45 minutes raises an alert. Support calls. If there is no answer, cancel with `shop_silent`. Three such cancels in 7 days propose a pause of the shop in [07](07-pharmacy-lifecycle.md).
8. **One checkout, several shops.** A checkout can create more than one order. Cancelling one does not cancel the others, and the page shows the others. The coupon goes back only when all of them are cancelled, as today (`S/application/orders/OrderCancellation.java:73`).
9. The pharmacist reads orders and decides prescriptions, but no longer cancels orders. Today that role can.

## Parcel states

`at shop` → `with rider` → `delivered`

`with rider` → `coming back` → `returned`

`with rider` or `coming back` → `lost`

## Failure cases

| Case | Behaviour |
|---|---|
| Staff cancel while the rider presses "delivered" | Both lock the order. The first one wins, and the other sees the new state |
| The payout was made before the cancel | Not possible, because a payout starts only at delivery |
| A rejected or suspended rider still has the parcel | ORD-4, ORD-5, ORD-7 and ORD-8 do not need a fresh location, unlike the rider's own steps |
| The message to the shop fails | The order still changes. The failed message is in the send log of [20](20-communications.md) |
| A bulk cancel stops in the middle | Finished orders stay finished. Starting it again continues with the rest |

## Server and data

- Store on each step: rider, public code, internal note. `customer_order_event` already has a person and a note (`M/V43__order_money.sql:19`).
- Stop writing the staff note to the order's status note (`S/application/orders/OrderBook.java:49`). Clean the notes that exist.
- New parcel record per order and shop, with state, times and photos.
- Move the delivery step out of the rider service, so that ORD-8 and the rider use the same code.
- Remove the delivery code from every staff answer (`S/application/orders/AdminOrderService.java:125`).
- Add shop messages for cancelled, reassigned and coming back (`S/application/notifications/PharmacyNotice.java:23`).
- The partner console needs a small change: "Parcel received back". Without it, support confirms after a call.

## Acceptance criteria

- **AC-1** Given an order on the way, when support cancels it, then stock is unchanged until ORD-4 is done, and the shop and the rider have a message.
- **AC-2** Given a cash order with the money collected, when support cancels it, then a refund for the full amount exists and the rider's held cash is unchanged.
- **AC-3** Given 06 is not built, when support cancels that order, then the server refuses with "Cash was collected. Record the refund first."
- **AC-4** Given rider A has an order before pickup, when support finds another rider, then the timeline names rider A, and A gets no offer for this order.
- **AC-5** Given a new code is sent, when support or a pharmacist loads the order, then no code is in the server's answer, and the customer's app shows the new one.
- **AC-6** Given the rider's phone is off, when the customer reads the correct code to support, then the order is delivered, the payout exists, the rider is paid once, and the reward is given once.
- **AC-7** Given a wrong code 5 times through support, then the code is locked, just as for a rider.
- **AC-8** Given a cancel with the note "customer seems drunk", when the customer's app loads the order, then the note is not in the answer.
- **AC-9** Given an accepted order without any action for 45 minutes, then an alert "silent shop" exists.
- **AC-10** Given 12 orders in a bulk cancel and one that was just delivered, then 11 are cancelled, and the twelfth is listed as "already delivered".
- **AC-11** Given a parcel is lost with goods above the limit, when support records it, then it waits for an admin.
- **AC-12** Given a parcel is lost before the cash was collected, when it is recorded, then the order is cancelled, customer, shop and rider have a message, and finance can decide who bears the cost.

## From the old modules

Taken: time per state, links to pharmacy, customer and rider, notes, and the filter for orders without a rider (04), cancelled after pickup (12). Dropped: "no button that cancels" and "no reassignment", because both exist.

## Out of scope

Creating an order for a customer, changing items or prices of a placed order, a live map, moving an order to another shop (Q6).

## Assumptions

- 45 minutes for a silent shop and 24 hours for a returned parcel are starting values.
- A shop can confirm a returned parcel in its console later. Support does it first.

## Open questions

- Q6 in the [README](README.md).
- Does a rider get paid for bringing a parcel back?
