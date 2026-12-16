# 11 Platform

status: pending

order: 11

depends: 01-shell

## Outcome

Admin can see staff, read the audit log from module 01, and turn four platform switches. Announcements are stored and not delivered.

## Current behavior

`/users` is `canManageUsers` (admin only) and manages platform staff. Module 01 adds `/audit` for the same check. There is no platform flag table and no announcement table.

Pharmacy suspend is per pharmacy (module 02). It is not one of these flags.

## Staff

Keep `/users` and its create and role edits. Add last-active only if the account row already stores a last-login or last-seen time. If it does not, omit the column. Do not add a session table to fill it.

## Flags

Table `platform_flag`: `name` primary key, `enabled` boolean, `actor_id`, `updated_at`. Seed exactly these rows, all `enabled=true`:

| Name | What a false value does |
| --- | --- |
| `pharmacy_applications` | `POST` of a new pharmacy application returns 409, detail `New pharmacy applications are paused.` |
| `rider_applications` | Rider profile create returns 409, detail `New rider applications are paused.` Profile update for an existing rider still works. |
| `customer_coupons` | `POST /api/v1/customer/coupons/preview` returns 409, detail `Coupons are paused.` |
| `app_section_publish` | The publish route from module 08 returns 409, detail `Publishing app sections is paused.` Unpublish still works. |

`GET /api/v1/admin/flags` and `PUT /api/v1/admin/flags/{name}` with `{ "enabled" }`. Admin only. Unknown name is 404, detail `Flag was not found.`

Audit `platform.flag` with reason null and record id the flag name.

`/flags` is on the nav for `canManageUsers`, group **Staff management**. Each row is the name, enabled, and a switch. Turning a switch saves immediately.

Module 08's publish route must check `app_section_publish`. If module 08 is not done, this module still seeds the flag and the publish check is added when 08 lands. Do not build publish inside this module.

## Announcements

Table `platform_announcement`: `id`, `audience` (`partner`, `customer`, or `rider`), `body` (required, max 500), `starts_at`, `ends_at`, `actor_id`, `created_at`.

`GET` and `POST /api/v1/admin/announcements`. Admin only. Post requires audience, body, starts, and ends. `ends_at` must be after `starts_at`, else 400, detail `End must be after start.`

No customer, rider, or partner route returns these rows. `/announcements` lists them and has a create form. The page states that nothing is sent to the apps.

Audit `platform.announcement` with reason null.

## Out of scope

Push, email, or an in-app banner. Per-pharmacy flags beyond suspend. Deleting a flag.

## Done when

- `customer_coupons` false makes coupon preview return the detail above, and true leaves preview behavior as it is today.
- An announcement POST does not call the notifications module.
- A support account receives 403 on `PUT` flags.
- `apps/partnerconsole` has no diff.
