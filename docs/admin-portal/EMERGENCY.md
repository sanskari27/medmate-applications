# Emergency: nobody gets in, or the wrong person is in

Read one line, do it, then read the next line. Do not skip the checks.

| What happened | Go to | Who |
|---|---|---|
| Money or data goes out **right now**, and you cannot stop the person | [Change the secrets](EMERGENCY-SECRETS.md#the-first-five-minutes), step 1 | With the person for the server. **Is this person the problem? Tell them nothing** and call person 2 |
| The person who controls the server, or a developer, works against you | [Change the secrets](EMERGENCY-SECRETS.md). **Do not tell this person.** Call person 2 of your paper | With person 2 |
| Somebody knows the settings of the server, or was in the server or the database | [Change the secrets](EMERGENCY-SECRETS.md) | With the person for the server |
| Your phone is lost or stolen, and you have your recovery codes | [Case 1](#case-1-the-phone-is-gone-and-you-have-codes) | You alone |
| Your phone is lost or stolen, and you have no codes | [Case 2](#case-2-the-phone-and-the-codes-are-gone) | With another admin, or with the person for the server |
| **Only your** phone gets no SMS or has no network | Restart the phone. Then call your operator from another phone: "Did somebody change my SIM?" **No:** wait until it works. **Yes, or they do not know:** do case 1 or case 2 now | You alone |
| Nobody gets an SMS | [Case 3](#case-3-no-sms-arrives) | You alone |
| An admin, a member of staff or a stranger in the portal works against you | [Case 4](#case-4-the-wrong-person-is-in-the-portal) | You alone, or with a second person |
| No admin can sign in, and no phone is lost | [Case 5](#case-5-no-admin-can-sign-in) | With the person for the server |

In cases 1 to 5, customers, riders and shops notice nothing, except where a step says so.

**Nobody has tried this guide on the real server.** It was tried on a copy with invented data. Do the part "Today" now, because it shows whether the ways below work for you.

## Your paper

Print this page and fill it in by hand. Never write the answers into this file. Keep the paper in a safe place, and not on the phone.

| | Name | Phone |
|---|---|---|
| Person for the server: can open a terminal on the server | | |
| **Person 2**: can do that too. Needed when the first one is away, or is the problem | | |
| Developers | | |
| Second and third admin | | |
| My mobile operator, to block a SIM | | |
| SMS provider | | |
| Hosting company of the server | | |
| Payment provider | | |

Web address of the admin portal: ______________________________

Name of the image (`test_server` shows it, write the part before the last `:`): ______________________________

Put these with it:

- your recovery codes
- a list with the names and numbers of all admins, staff, shops with their employees, and riders. In an emergency the portal can be off, or show a wrong number
- the bank details of your riders and shops, or where finance keeps them
- the line `MEDMATE_DATA_KEY` of the server, see below. If it is lost, nobody can ever read the stored Aadhaar, PAN and bank numbers again

## Today, before anything happens

This takes about an hour, once, on a calm day.

**You alone**

1. Fill in the paper. The accounts at the hosting company, GitHub and the providers must belong to **you**, and not to the person for the server.
2. Sign in to the portal and open **Your account**. Confirm your email address, or no alert reaches you. Create the recovery codes and print them.
3. Ask a second and a third person to become admins. Each of them signs in once. An admin who never signed in does not count.

**With the person for the server, and again with person 2.** They type, and you watch.

4. They save this file and [EMERGENCY-SECRETS.md](EMERGENCY-SECRETS.md) on their own computer: on GitHub, open the file and press **Download raw file**. Not by mail, chat or PDF, because these change the text. Do it again after each change of the files.
5. They sign in to the server as the user `medmate`, each with an own key, and paste [the block](#the-block-for-the-terminal) from the saved file. It must say `READY`.
6. Type `test_server`. It must say `GOOD`. Write the name of the image on your paper. Type `people`. You must know every line.
7. Type this, and write the line on your paper:

```bash
grep '^MEDMATE_DATA_KEY=' ~/medmate-applications/.secrets/pharmacy_crm_server.env
```

If one of them does not work, ask the developers today.

## Case 1: The phone is gone, and you have codes

**The first five minutes, alone.** Do not ask another admin to press **End all sessions** for you: that deletes your codes.

1. Call your mobile operator: block the SIM. Did somebody move your number to another SIM? Then block the number. **If they cannot do it at once, go to case 2**, because the other person can sign in by SMS again and again.
2. Open the portal on another device. Press **No SMS? Use a recovery code**. Type your number and one code. If no code works, somebody made new ones: go to case 2.
3. Open **Staff**, open your own page and press **End all sessions**. The lost phone is out. You are signed out here too.

**Then**

4. Sign in with the next code. Open **Your account** and create new recovery codes **now**. All old ones stop working.
5. Do the [check](#check-what-the-person-did).
6. Get a new SIM with the same number.

## Case 2: The phone and the codes are gone

### Another admin can sign in

**The first five minutes**

1. Call your mobile operator: block the SIM or the number.
2. The other admin opens **Staff**, your page, and presses **End all sessions**. The lost phone is out and your codes are deleted. **If the operator could not block the number,** the other admin presses **Suspend now** instead. You cannot sign in then, and the finder cannot either. **It ends after 24 hours, and then the finder can come back.** Before that, the operator must block the number, or you do step 5.

**Then**

3. Do the [check](#check-what-the-person-did) together.
4. **You get the same number again:** the other admin presses **End the suspension**, if there was one. Sign in by SMS and create new codes. Done.
5. **The number is gone for good:** the person for the server types [`change_number`](#the-block-for-the-terminal). It asks for the old number, for the word `admin`, and for the new number. Sign in with the new one by SMS. Open **Your account**, confirm your email address again, and create new codes.

### You are the only admin

**The first five minutes**

1. Call your mobile operator: block the SIM or the number.
2. **Do not wait for a new SIM.** The lost phone is still signed in. The person for the server pastes [the block](#the-block-for-the-terminal) and types `close_account`, with your number and the word `admin`. When it says `DONE`, the finder is out.
3. Look at the list that follows. Is there somebody whom you do not know, with `YES`? Type `close_account` again for that number.

Nobody is an admin now. Your staff can work, and you have time for the rest.

**Then, with your new SIM**

4. **Same number:** type `make_admin`. **Other number:** type `change_number`, as in step 5 above. It must say `DONE`.
5. Sign in by SMS. Open **Your account**, confirm your email address, and create new codes.
6. Do the [check](#check-what-the-person-did).

## Case 3: No SMS arrives

Is it **only your** phone? Then it is not this case, look at the table on top. Customers, riders and shops get no code either. Whoever is signed in can go on, and a shop with a PIN can sign in.

**The first five minutes, alone**

1. Do not sign out. An open session goes on without SMS.
2. If you must sign in, press **No SMS? Use a recovery code**. Each code works once.
3. Call the SMS provider. **Channel health** in the portal shows since when it fails.

**Then**

4. Admins without codes, and all other staff, must wait. No command on the server replaces an SMS.
5. When SMS works again, open **Your account** and create new codes if few are left.
6. All admins got an email for each code that was used. Was one of them not from you or a colleague? Go to case 4.

## Case 4: The wrong person is in the portal

### You can still sign in

**The first five minutes, alone**

1. Open **Staff** and open the page of that person.
   - **Staff:** press **Disable**. The person is out, for good. Go to step 3.
   - **Admin:** press **Suspend now**. The person is out, but **only for 24 hours**. After that the person comes back, and you cannot suspend them again for 7 days. So do step 2 today.
   - **A stranger uses your own account:** open your own page and press **End all sessions**. Sign in by SMS and create new codes, because the old ones are deleted. Is your phone or your number gone? Do case 1 or 2. Does the stranger come back? Do step 3.

**Then, for an admin, within 24 hours and before any long work**

2. Make it final:
   - **There is a third admin:** this admin opens the same page and presses **Confirm the removal**.
   - **There is none:** the person for the server pastes [the block](#the-block-for-the-terminal) and types `confirm_removal`, with the number of the **suspended** person. It must say `DONE`.
3. Could this person know the settings of the server, or be in the server or the database? Then [change the secrets](EMERGENCY-SECRETS.md) **now, before the check**. Otherwise the person can still come in, and can write any name into the audit log.
4. The page of the person must say **Disabled**. Do the [check](#check-what-the-person-did) with this name.

**They only end your sessions, again and again?** They can do this twice within 24 hours, and your codes are gone after the first time. Sign in by SMS and start with step 1.

### They were faster and suspended you

**Another admin is still active:** call this admin. They do step 1 above. You come back by yourself 24 hours after your suspension.

**Nobody else is active.** The person for the server does this in the first five minutes:

1. Paste [the block](#the-block-for-the-terminal). Type `close_account`, with the number of the person who works against you. **Not yours.**
2. Type `make_admin`, with **your** number. It must say `DONE`. Sign in by SMS.

Then go on with step 3 above.

## Case 5: No admin can sign in

All admins are disabled or suspended, or the only one never got in.

**The first five minutes, with the person for the server**

1. Paste [the block](#the-block-for-the-terminal). Type `make_admin`, with the number that should get in. Read the answer:
   - `DONE`: sign in by SMS.
   - "This admin could sign in all the time": try it, and look at case 3.
   - "An admin can sign in": the list below it shows who, with `YES`. Is it the wrong person? Do "They were faster" in case 4. Is it you with a wrong number? Type `change_number`.
   - "A staff account already exists": use another number.

**Then**

2. Open **Your account**, confirm your email address and create recovery codes. A new account has no name: open **Staff**, your own page, **Change name**.
3. Do the [check](#check-what-the-person-did).

## Check what the person did

Do this after every case in which somebody else was inside.

1. **Approvals** and **My requests**: reject or withdraw every request that nobody of you made. Do this first, because a request of an only admin runs by itself after 24 hours.
2. **Staff**: is there somebody whom nobody of you added, or with more roles than before? Look at **Created by** and **Last sign-in**. Disable the account. For an admin do case 4.
3. **Your account**: is the email address yours? Do the codes have the date of today?
4. **Audit log**: choose the name of the account that was open. Read every line since then: new people, roles, codes, approvals, payments, and shops and riders that were approved.
5. **Riders**, **Bank changes**, and **Payouts**, the page of each shop, **Bank details**: before you confirm new details, call the rider or the shop on the number of your paper. Did this person confirm some for a shop already? Press **Put pharmacy on hold** there first.
6. Bring back what was stopped wrongly: enable the people under **Staff**, and let everybody ask again for a request that was rejected.

## The block for the terminal

The person for the server opens a terminal **on the server, as the user `medmate`**, pastes the whole block, and presses Enter. As another user, type `sudo -iu medmate` first. The block changes nothing. It must end with `READY`. If it does not, press Ctrl and C together, and paste it again. A new terminal needs it again.

**Damaged twice?** Do not paste. In a terminal on the computer with the saved files, type `scp EMERGENCY.md EMERGENCY-SECRETS.md medmate@ADDRESS:` with the address of the server. Then type this on the server. For the second block, write `EMERGENCY-SECRETS.md`:

```bash
source <(tr -d '\r' < ~/EMERGENCY.md | sed -n '/^read -r -d/,/^if .*cksum/p')
```

**Is there only the web console of the hosting company?** It often damages a long text. Use it only to put your own SSH key into `~/.ssh/authorized_keys` of `medmate`, and then sign in from a normal terminal.

| Type this | What it does |
|---|---|
| `people` | Shows who can enter the portal. Changes nothing |
| `test_server` | Tests if `make_admin` would work. Changes nothing |
| `make_admin` | Makes your number an admin, or switches your account on again. Works only while no admin is active |
| `confirm_removal` | Makes the suspension of an admin final |
| `close_account` | Signs one person out everywhere and disables the account. Undo it in the portal: **Staff**, **Enable** |
| `change_number` | Gives an account another number, signs it out everywhere and, for admins and staff, switches it on. The history stays |

Each one asks its questions, checks the answers, and says `DONE`, or `STOP` with the reason. **After `STOP`, nothing was changed.** You can type each of them twice. Write down who changed what and when, because the last two are not in the audit log.

<!-- For developers: after each change of this block, put the new result of `cksum <<< "$BLOCK"` into its last line. Otherwise the block says that it is damaged. -->

```bash
read -r -d '' BLOCK <<'END_OF_BLOCK'
SETTINGS=~/medmate-applications/.secrets/pharmacy_crm_server.env
SERVER=pharmacy_crm_server-pharmacy_crm_server-1
DB=$(sed -n 's#^DATABASE_URL=.*/\([^/?]*\).*#\1#p' "$SETTINGS")

stopped() { echo "STOP. Nothing was changed. $1"; return 1; }

db() {
  docker compose -f /opt/stack/postgres/compose.yaml exec -T -e PGOPTIONS='-c search_path=public -c session_replication_role=origin' postgres \
    psql -X -q -P pager=off -P footer=off -v ON_ERROR_STOP=1 -U postgres -d "${1:-$DB}"
}
one() { printf '\\pset tuples_only on\n\\pset format unaligned\n%s;\n' "$1" | db "$2"; }

people() {
  db <<'SQL'
select phone, display_name as name, account_type as type, email,
  (select string_agg(subtype, ', ') from staff_subtype s where s.account_id = a.id) as roles,
  case when disabled then 'no, disabled' when suspended_until > now() then 'no, suspended' else 'YES' end as can_enter
from account a where account_type in ('admin', 'staff') order by can_enter desc, type, phone;
SQL
}

number() {
  read -rp "$1, ten digits: " N
  N=${N//[ -]/}; N=${N#+91}
  [[ $N =~ ^[6-9][0-9]{9}$ ]] || stopped 'This is not a mobile number with ten digits.'
}
kind() {
  read -rp 'What is this person on your paper: admin, staff, shop, rider or customer? ' K
  case $K in
    admin | staff) TYPES="'admin', 'staff'" ;;
    shop) K=pharmacy; TYPES="'pharmacy'" ;;
    rider | customer) TYPES="'$K'" ;;
    *) stopped 'Type one of the five words.' ;;
  esac
}
sure() {
  read -rp "$1 Type yes: " YES
  [ "$YES" = yes ] || stopped 'You did not type yes.'
}
person() {
  P=$(one "select phone, display_name, account_type, case when disabled then 'disabled' when suspended_until > now() then 'suspended' else 'can sign in' end from account where phone = '+91$N' and account_type in ($TYPES)")
  [ -n "$P" ] || { stopped "Nobody of this kind has the number $N."; return 1; }
  echo "$P"
}
OUT="update refresh_session set revoked = true, revoked_at = now() where not revoked and account_id in (select id from who);
delete from recovery_code where account_id in (select id from who);
delete from pin_credential where account_id in (select id from who);
delete from device_push_token where account_id in (select id from who);
update approval_request set state = 'expired', decided_at = now() where state = 'waiting' and asked_by in (select id from who);"

close_account() {
  number 'Number of the person who must go out' && kind && person && sure 'Is this the person who must go out?' || return 1
  if db <<SQL
begin;
create temp table who on commit drop as select id from account where phone = '+91$N' and account_type in ($TYPES);
update account set disabled = true, session_epoch = session_epoch + 1 where id in (select id from who);
$OUT
update support_case set status = 'waiting', assignee_id = null where status = 'open' and assignee_id in (select id from who);
commit;
SQL
  then person; echo 'DONE. This person is out, if the line above says disabled. Who can enter now:'; people
  else stopped 'Call the developers.'; fi
}

change_number() {
  number 'Number that the list shows now' && kind && person || return 1
  OLD=$N
  number 'Right number from your paper' || return 1
  if [ "$OLD" != "$N" ] && [ -n "$(one "select 1 from account where phone = '+91$N' and account_type in ($TYPES)")" ]; then
    stopped "There is already an account with $N. If it belongs to the same person, type change_number again with $N in both questions."; return 1
  fi
  sure "Change $OLD to $N, and sign this person out everywhere?" || return 1
  MORE=; case $K in admin | staff) MORE=", account_type = '$K', disabled = false, invited = false, suspended_until = null, email = null, proposed_email = null" ;; esac
  if db <<SQL
begin;
create temp table who on commit drop as select id from account where phone = '+91$OLD' and account_type in ($TYPES);
update account set phone = '+91$N', session_epoch = session_epoch + 1$MORE where id in (select id from who);
$OUT
commit;
SQL
  then person; echo "DONE, if the line above shows $N. This person signs in by SMS now."
  else stopped 'Call the developers.'; fi
}

ask() {
  curl -s -m 20 -w '\n%{http_code}\n' -X POST -H 'Content-Type: application/json' \
    -H "Authorization: Bearer ${3:-$(sed -n 's/^ADMIN_BOOTSTRAP_TOKEN=//p' "$SETTINGS")}" -d "{\"action\":\"$1\",\"phone\":\"$2\"}" \
    "http://$(docker inspect -f '{{.NetworkSettings.Networks.web.IPAddress}}' "$SERVER" 2>/dev/null):8082/auth/admin-bootstrap"
}
refused() {
  case $(echo "$1" | tail -n 1) in
    000) stopped 'The server does not run. Type: docker start '"$SERVER"', wait two minutes, and try again.' ;;
    404) stopped 'The server has no ADMIN_BOOTSTRAP_TOKEN, or no admin has this number. Call the developers.' ;;
    401) stopped 'The server runs with other settings than the file. Call the developers.' ;;
    429) stopped 'Too many tries. Wait 15 minutes.' ;;
    *) stopped "The server says: $(echo "$1" | sed -n 's/.*"message":"\([^"]*\)".*/\1/p')" ;;
  esac
}
test_server() {
  A=$(ask enable test)
  case $A in *400) echo 'GOOD. The server runs, and make_admin works when no admin is active.'; docker inspect -f 'Image: {{.Config.Image}}' "$SERVER" ;; *) refused "$A" ;; esac
}
make_admin() {
  number 'Your own number' || return 1
  A=$(ask enable "$N")
  case $A in
    *'"result":"enabled"'* | *'"result":"created"'*) echo "DONE. $N is an admin. Sign in by SMS now." ;;
    *'"result":"unchanged"'*) stopped 'This admin could sign in all the time.' ;;
    *) refused "$A"; people; return 1 ;;
  esac
}
confirm_removal() {
  number 'Number of the suspended admin' || return 1
  A=$(ask confirm_suspension "$N")
  case $A in *'"result":"removed"'*) echo "DONE. $N is out for good."; people ;; *) refused "$A" ;; esac
}

if [ ! -r "$SETTINGS" ]; then stopped "The settings are not here. You are $(whoami) on $(hostname). You must be medmate on the server."
elif [ -n "$DB" ] && [ "$(one 'select 1')" = 1 ]; then echo "READY. Database: $DB"
else stopped 'The database does not answer. Call the developers.'; fi
END_OF_BLOCK
if [ "$(cksum <<< "$BLOCK")" = '1390132291 6003' ]; then eval "$BLOCK"; else echo 'STOP. Nothing was changed. The block arrived damaged. Paste it again.'; fi
```
