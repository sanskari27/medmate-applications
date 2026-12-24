# 19 Coupons, offers and referrals

Needs: [03](03-approvals-and-corrections.md).

## Outcome

MedMate knows before a campaign what it can cost, who pays for it, and afterwards what it brought. Abuse is visible early.

## Three different things

| | Coupon | Offer | Referral |
|---|---|---|---|
| Who creates it | MedMate, or a pharmacy | A pharmacy | Fixed rule |
| Where | Customer app, with a code | Mainly at the shop's counter | Customer app |
| Paid by | Must be stated. Today always the pharmacy | The pharmacy | MedMate, as MedMate Money |

## Use cases

| Who | When | Why |
|---|---|---|
| Sales | A new area starts | A coupon for 200 first orders, at most ₹10,000 in total |
| Finance | Before pay day | See which discounts MedMate must cover |
| Sales | A shop's coupon says 90% off | Call the shop, or stop it |
| Finance | Ten accounts, one phone model, one address | See the pattern before money is given |

## Today

- Admin and sales create platform coupons with limits per coupon and per customer, dates and shops (`M/V17__coupons.sql:4`). A percentage can be 100 without a highest amount.
- Nobody approves, and the person who created or changed a coupon is not stored.
- Every discount lowers the payout of the pharmacy (`S/application/orders/PayoutService.java:68`), also for a coupon of MedMate.
- The number of uses is shown. The value of the order is stored as 0 (`M/V17__coupons.sql:2`).
- Shops have their own coupons and offers. Admin cannot see them.
- A referral gives ₹100 to both customers after the first order of the invited one (`S/application/customer/CustomerWalletService.java:82`). The app has no field for the code yet, so nobody can use it.

## Screens and data

| Screen | Shows |
|---|---|
| Coupons | Code, funder, state, uses, spent of budget, end date, created by |
| Coupon | Rules in one sentence, forecast of the highest cost, uses with order, discount and customer, new and repeat customers |
| Pharmacy coupons and offers | Shop, name, discount, dates, state. Read-only, except for a stop |
| Referrals | Inviter, invited, first order, credit, marks, corrections |

## Actions

| Id | Action | Who | Allowed when | Effect | Reason | Second person | Audit | Priority |
|---|---|---|---|---|---|---|---|---|
| CPN-1 | Create or change a platform coupon | Sales | Budget, end date and limit per customer are set. The funder is MedMate, and sales cannot change it | Starts after approval, if one is needed | none | When the budget is above ₹10,000, or the discount above 30% | `coupon.change` | P0 |
| CPN-2 | Stop a coupon | Sales | Active | No new use. Orders that exist keep the discount | code | No | `coupon.stop` | P0 |
| CPN-3 | Set who pays | Finance | Before the first use | MedMate, pharmacy, or a share in percent | text | When a pharmacy pays: its agreement must be attached | `coupon.funder` | P0 |
| CPN-4 | Stop a pharmacy's coupon or offer | Sales | Misleading, or above a legal limit | The shop is told why | code | No | `offer.stop` | P1 |
| CPN-5 | Hold a referral credit | Finance | A mark exists | The credit is not usable until the decision | code | No | `referral.hold` | P1 |
| CPN-6 | Refuse a held referral credit | Finance | On hold | Corrected by CUS-8 in [09](09-customers.md) | code | Above the limit | `wallet.correct` | P1 |
| CPN-7 | Change the reward amounts | Admin | See [21](21-settings.md) | For orders from the start date | text | Always | `setting.change` | P1 |

## Rules

1. **Funder.** Each coupon has one, and it is saved with the order. The platform's coupons are funded by MedMate unless the pharmacy agreed in writing (Q4). A coupon of a pharmacy is always funded by that pharmacy.
2. **Effect on the payout.** The part of MedMate does not lower it. See rule 8 in [12](12-payouts.md).
3. **Existing coupons.** Before launch, each existing coupon gets a funder. Orders that are already placed stay as they were.
4. **Budget.** The coupon stops by itself when the budget is used. The last use may not go above it.
5. **Forecast.** The dialog shows the highest cost: uses × highest discount. Without a highest discount, the coupon cannot be saved if it is a percentage.
6. **Cancelled orders** give the use and the budget back, as today for the use.
7. **Marks for abuse.** Several accounts with the same address, device or receiver phone; inviter and invited with the same address; many accounts with only one order. A mark starts a check, never a punishment.
8. **Medicine advertising.** Discounts on prescription medicine may be restricted. To confirm with the pharmacist and a lawyer before the first campaign.

## States

Coupon: `draft` → `waiting` → `active` → `ended`, `stopped` or `used up`.

Referral credit: `given` → `on hold` → `given` or `refused`.

## Failure cases

| Case | Behaviour |
|---|---|
| The coupon stops during a checkout | Checkout says so, and shows the new total. It does not order silently at the higher price |
| Two orders use the last part of the budget | The coupon row is locked. One gets the discount, the other is told |
| The order is split between two shops | Budget and funder count for each part |

## Server and data

- Add funder, share, budget, spent amount, created by and changed by to coupons. Store the order value and the share per use.
- The use is counted at checkout (`S/application/orders/CheckoutService.java:196`). The budget must be checked in the same transaction.
- A read route for pharmacy coupons and offers. The tables exist.
- The database allows a wallet entry `referral` only with 100 (`M/V43__order_money.sql:10`). To change the amount, change this check first.
- The link between inviter and invited is only on the wallet (`M/V16__customer.sql:87`), not on the entry. Store it on the entry for new credits.

## Acceptance criteria

- **AC-1** Given a coupon of MedMate with a ₹50 discount, when the order is delivered, then the payout base is the full price of the goods.
- **AC-2** Given sales saves a new coupon, then its funder is MedMate. When sales sends another funder to the server, then it is refused.
- **AC-3** Given a budget of ₹1,000 with ₹980 used, when an order would get ₹50, then the coupon is refused as used up.
- **AC-4** Given a coupon of 40%, when sales saves it, then it waits for a second person.
- **AC-5** Given a pharmacy offer, when sales opens it, then there is no button to change it, only to stop it.
- **AC-6** Given inviter and invited have the same address, then the referral has a mark.
- **AC-7** Given a coupon was changed, then the audit log shows person, old and new values.

## From the old modules

Taken: number of uses, read-only list of offers (09), list of referrals (15). Changed: the list needs the link to the invited customer, which is not stored on the entry today.

## Out of scope

Personal coupons for one customer, loyalty levels, points of a pharmacy.

## Assumptions

- ₹10,000 and 30% are starting values.

## Open questions

- Q4 in the [README](README.md).
- Should the referral wait until the app can use a code and MedMate Money can be spent?
