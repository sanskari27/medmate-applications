# Change the secrets of the server

Do this when somebody who worked with the server leaves in a conflict, when a stranger saw the settings, or when somebody was in the server or the database. Whoever knows a secret does not need an account. A disabled admin can still use it.

**New secrets alone are not enough.** An open session or an own account that the person made goes on working. So the order is: take the keys away, prepare, close, clean, start with new secrets, check. Because everything is off while you clean, nobody can be faster than you.

**Who does this:** you, with the paper from [EMERGENCY.md](EMERGENCY.md#your-paper), and the person for the server, who types. **Is this person the problem, or one of the developers? Then tell them nothing.** Take person 2. If person 2 cannot get into the server, call the hosting company from your own account, and ask them to help person 2 to put an own SSH key there. Where this guide says "the developers", take somebody who is not the problem.

**What this does to others**

| Who | While the server is off, about one hour | Afterwards |
|---|---|---|
| Shops | They cannot bill in the program. They write bills on paper | **Everybody signs in by SMS. All PINs are gone.** The owner of each shop sets a new PIN, for the own account and for each employee |
| Riders | No new orders. They cannot mark an order as delivered. Riders on the road finish by phone and mark it later | They sign in by SMS |
| Customers | They cannot open the app or order | They sign in by SMS. An order that no shop answered for 2 hours is cancelled by itself |
| Staff and admins | The portal is off | They sign in by SMS. All recovery codes are gone. Requests that wait must be asked again |
| Clinic | It is off too, and it restarts | Nothing, unless you change its secrets too |

**Nobody has tried this on the real server**, on GitHub or at the providers. It was tried on a copy with invented data. The hour is a guess. If a command says that a file does not exist, stop and ask the developers. Do not guess.

## The first five minutes

1. **Does money or data go out right now?** Then stop the server now. Nobody can order, bill or deliver from this moment, and nothing is lost. Go on with step 2. If nothing goes out, leave it on and do not type this:

```bash
docker stop pharmacy_crm_server-pharmacy_crm_server-1
```

2. **Only if the server still runs:** does the person have an account in the portal? Do step 1 of [case 4](EMERGENCY.md#you-can-still-sign-in). If the server is off, skip this. `clean` does it later.
3. Remove the person from the hosting account and from GitHub (**Settings**, **Collaborators**). Tell everybody: nobody merges anything until this is over. In GitHub under **Deploy keys**, one key belongs to the server itself. Leave that one.
4. Remove the person from the accounts at the SMS, storage, mail and payment providers. Change each password that you shared. **Whoever can open the SMS account may read sign-in codes there.**
5. Open **two** terminals on the server and keep both open until the end. In the second one, open the file `~/.ssh/authorized_keys` of **each** user, also of `root`, for example with `nano`. Each line is a key, and its owner often stands at the end.
   - Put a `#` in front of each key of this person, and of each key that nobody of you knows. Then it does not work, and you can undo it.
   - Put a `#` in front of the line with `command=` too. That is the key of the deploys, and you replace it in part 4.
   - Does this person have an own user on the server? Lock it: `sudo usermod --lock --expiredate 1 NAME`. Never do this with `medmate` or `root`. Did the person know their password? Change it: `sudo passwd medmate`.
6. Try that you can still sign in to the server from a third terminal. If not, repair the file in the second one.
7. Type `who`. The second column has a name for each open terminal, for example `pts/7`. In each of your own terminals, `tty` shows its name. End every other one: `sudo pkill -KILL -t pts/7`

**Was the person on the server itself, and did not only see the settings?** This is always so when it is the person for the server. Then a program can be left there that this guide does not find. Do everything here, and ask today for a new server.

**It was a false alarm?** Remove each `#` that you put in front of a key, also at the line with `command=`. Then start the server again as it was. After `close_database`, do not use this line. Type `start_server` instead, answer `yes`, and do part 4:

```bash
docker start pharmacy_crm_server-pharmacy_crm_server-1
```

## Part 1: Prepare

Nobody notices anything in this part.

1. In the first terminal, paste [the block of EMERGENCY.md](EMERGENCY.md#the-block-for-the-terminal), and then [the second block](#the-second-block) from the end of this page. Both change nothing, and both must end with `READY`.

   Damaged twice, or only a web console? See [the other way](EMERGENCY.md#the-block-for-the-terminal).

   Each step below is now one word. It checks first if it is its turn. It says `DONE` or `GOOD`, or it says `STOP` and why. **After `STOP`, do not go on,** except where the step says so. You can type each word twice.
2. Type `prepare`. It copies the old settings into the folder `~/emergency`, and writes a new text, `new.txt`, with new passwords for the databases, a new `JWT_SECRET` and a new `ADMIN_BOOTSTRAP_TOKEN`. The server does not use them yet.

   Is there a folder from an **earlier** emergency? Then it asks, and you answer `earlier`. It never uses the old text again.

   **This folder is your way back.** It stays on the server and nowhere else: not in an email, a chat, a cloud folder or on GitHub. You delete it at the end of part 5.
3. Make new keys at the providers with [the table](#keys-that-you-make-at-the-providers). **You** sign in at the provider, because the accounts are yours, beside the person for the server. Are you not together? Read the key out by phone. Never send it by chat or mail. **Do not delete the old ones yet.** Put the new ones into the text with `nano ~/emergency/new.txt`. Change only what stands after the first `=`. If the same old value stands there twice, change both.
4. Type `check_text`. It must say `GOOD`. It shows which settings are new, and **which are still the old ones**.
5. Do not start part 2 before a developer has answered the phone and can help in the next hour. Is the server off already, because money went out? Then go on without one.
6. Call the shops, the clinic, and the riders who are on the road: the server is off now for about an hour.

## Part 2: Close and clean

Everybody is offline from step 1 until part 3 is done.

**You cannot go on, and no developer answers?** Nothing is lost while the server is off. If the shops cannot wait, type `start_server` and answer `yes`. The server starts with the new secrets. But if `clean` never said `DONE`, the person may still come in by an old session, an own account or a hidden helper. So pay nobody, and later start again at part 2, step 1.

1. Type `close_database`. It stops the server and closes the database, so that only this terminal can reach it. It makes a copy of the database with everything that the person did. Then it locks every user of the database who is not in `new.txt`, and gives the others their new passwords.

   Look at the last lines. The user `postgres` belongs there. Is there another user **with all rights** whom you do not know, or did the person know the password of such a user? Then the person was on the server itself, see above.
2. Type `look`. It changes nothing.
   - **Hidden helpers:** they can undo what you do next. If it does not say `GOOD`, call the developers before you go on. The search knows only the usual places, and `GOOD` is no proof. The developers must compare the whole database later, see part 5.
   - **People:** compare **every** line with your paper: number, name, email address, roles, and also the shops with their employees and the riders. A known name with a wrong number is the trick to look for. That person gets no SMS, and somebody else gets it.
3. Put right what is wrong, one after the other. Call the person on the number of your paper if you are not sure.
   - **Wrong number, wrong email address, `admin` and `staff` mixed up, or one of your people is disabled or suspended:** type `change_number`. If only the number is right, give the same number twice. The email address is empty afterwards, and the person types it again in part 5.
   - **A shop, an employee or a rider whom nobody knows:** type `close_account`.
   - Admins and staff whom nobody knows: do nothing. The next step disables them.
4. Type `clean`. It asks for the number of the person who caused this, and then for the numbers of all admins and staff who **may** come in. **Leave out the person who caused this, even if your paper lists them.** It disables all others, and deletes all sessions, sign-in codes, recovery codes, PINs and the addresses for messages to phones. It closes each request that waits for approval. **Orders, bills, stock and money stay.**

   Read the list at the end: only your people may have `YES`. If somebody is missing, type `change_number` for this person, and then `clean` again.
5. Type `clean_payments`. It has two parts, and each one says `DONE` or `STOP`. **After `STOP`, go on here,** because the person is out in any case. But pay nobody of this part until the developers have looked at it.
   - **Shops:** each payment that has not left goes back, and its orders are due again. Each shop with bank details goes **on hold**, so nobody can pay it before a call. You see the bank details, the newest on top, and the payments that are **sent to the bank** already. Copy both lists for part 5.
   - **Cash-outs of riders:** each approval of a cash-out that is not paid goes back.

## Part 3: Start

1. Type `start_server`. It opens the database again, tests the new passwords, starts the apps with the new settings, and tests that the new secrets work and the old ones do not. It takes a few minutes. **It must say `DONE`.** If it says `STOP`, read why. The server stays off, and nothing is lost. Repair it and type `start_server` again.

   Look at the image that it shows. The part before the last `:` must be the name on your paper. If not, somebody started a foreign program: stop the server and call the developers.
2. Is no admin of yours in the list? Type `make_admin` now, with your number.
3. Sign in by SMS.
   - The page says **"OTP could not be sent"**: the new key of the SMS provider is wrong. Copy it once more from the provider into `new.txt`, then `check_text` and `start_server`. **Never go back to the old key.**
   - The page asks for the code, and none arrives: your number in the list is wrong. Type `people`, and then `change_number`.
4. Open a prescription. Open the page of a rider, and press **Show** at the bank number.
   - **The prescription does not open:** the new key of the storage is wrong. Copy it once more into `new.txt`, then `check_text` and `start_server`.
   - **The number does not open:** call the developers. Nobody types a new number before that.
5. **Now delete the old keys** at the providers, because the person can still use them. Delete one **only if both are true:**
   - `check_server` does not list it under "still the old ones",
   - you saw that the new one works. [The table](#keys-that-you-make-at-the-providers) says how.

   Otherwise keep the old key and call the developers. Ask them also if another server uses the same key, because that one stops working.

The shops can work again. Tell them, the riders and the clinic.

## Part 4: GitHub, on the same day

The server runs without this. But the next deploy would bring the old settings back, so nobody merges before it is done.

1. The commands of steps 1 and 4 run on **the computer of the person for the server**, a Mac or Windows. On Windows, use the program Git Bash. Make a new key for the deploys. If it says that the file exists, answer `n` and use the one that you have:

```bash
ssh-keygen -t ed25519 -f new-deploy-key -N ''
```

2. On the server, in `~/.ssh/authorized_keys` of the user `medmate`, take the line with the `#`. Remove the `#`, and replace the old key with the text of `new-deploy-key.pub`. Keep the words in front of the key, also `command=`.
3. On GitHub, open **Settings**, **Secrets and variables**, **Actions**. Replace `MEDMATE_SSH_PRIVATE_KEY` with the text of the file `new-deploy-key`. Then delete both files from the computer.
4. In the same place, replace `MEDMATE_APP_ENVS` with **the whole** `new.txt`. This block, on the same computer, copies it without the screen, because a terminal can break long lines:

```bash
(
printf 'Address of the server: '; read -r ADDRESS
TEXT=$(ssh "medmate@$ADDRESS" 'cat ~/emergency/new.txt')
COPY=$(command -v pbcopy || command -v clip.exe)
case "$COPY$TEXT" in
  /*"--- pharmacy_crm_server"*) printf '%s' "$TEXT" | "$COPY"; echo 'GOOD. Paste it into GitHub now. Then copy some other text.' ;;
  *) echo 'STOP. Nothing was copied. The address is wrong, there is no new.txt, or this is no Mac or Windows computer.' ;;
esac
)
```

5. On the server, `git -C ~/medmate-applications rev-parse HEAD` shows the version that runs, as 40 letters and digits. On GitHub, open **Actions**, **Deploy**, **Run workflow**. Put this version into the first field, so that nothing else comes in. Leave **rollback** off. All apps restart for a moment. It can take up to 90 minutes, and the server works meanwhile.
6. **Green or red, type `check_server` on the server.** It must say `DONE`. If not, type `start_server`. After two minutes the server runs again.
7. Was it red? There is no hurry now. Read the last lines of the red step. If they show a secret, change that secret again.

| What you read | What to do |
|---|---|
| `Environment bundle must start with` or `Invalid environment line` | The text on GitHub is damaged. Do steps 4 to 6 again |
| `Permission denied (publickey)`, before anything else | The new deploy key does not fit. Do steps 1 to 6 again |
| `Permission denied (publickey)`, after a line with `git` | Somebody deleted the key of the server under **Deploy keys**. The developers make a new one |
| Anything else | Call the developers |

### The form of `MEDMATE_APP_ENVS`

Each app has a line with three dashes and its name, and its settings below. One setting for each line, no spaces around `=`, no line that starts with `#`. Your text has more lines. All values here are invented:

```text
--- clinic_server
DATABASE_URL=postgres://clinic_user:invented1@postgres:5432/clinic_example
MEDMATE_JWT_SECRET=invented2
--- partnerconsole
VITE_API_BASE_URL=https://api.example.com
--- pharmacy_crm_server
ADMIN_BOOTSTRAP_TOKEN=invented3
DATABASE_URL=postgres://shop_user:invented4@postgres:5432/shop_example
JWT_SECRET=invented5
MEDMATE_DATA_KEY=invented6
```

## Part 5: Check, and bring back what was real

**On the same day**

1. **Your account**: each admin types the email address if it is empty, confirms it, and creates new recovery codes.
2. **Staff**: correct the roles, and enable everybody whom you disabled by mistake. For an admin a second admin must agree, or it takes 24 hours when you are the only one.
3. **Requests that you closed** are under **Approvals** with the state "Expired": payments, bank details, rider rates, new and removed admins. Call each person who asked: "Was this you?" If yes, the person asks again.
4. Do the [check](EMERGENCY.md#check-what-the-person-did) for **every name**. Whoever knows `JWT_SECRET` can act in any name, and the audit log then shows that name. Ask each admin: "Did you do this?" **What was changed in the database is not in the log at all.**
5. Tell all shops: set a new PIN for yourself and for each employee. Open **Manage Users** and switch everybody off whom you do not know. Can a shop, a rider or a customer not get in? Call them on the number of your paper, and use `change_number`.

**Before the next payout**

6. Pay nobody before this is done. Somebody with the database can change bank details without a trace. **Call each rider who gets money, on the number of your paper and not of the portal.** The rider reads out the account number or the UPI id and the amount. Compare it with **Cash-outs**, where **Show** gives the full number, because the money goes to the details that stand there.
   - Only the details are wrong: press **Reject**. The amount goes back into the wallet, and the rider corrects the details and asks again.
   - The rider never asked for it, or the amount is wrong: **press nothing** and ask the developers, because **Reject** would add the invented amount to the wallet.
7. **Each payment on the list "Sent to the bank":** the money may have left already. Call the shop, and look at the statement of your bank. Open the payment under **Pharmacy payments**.
   - The money left, and the shop knows the account: press **Mark as paid**.
   - The money left to a **wrong account:** call your bank now and ask for it back. Press nothing and tell the developers.
   - The money never left: press **Mark as failed**. The orders are due again.
8. **Call each shop on the list of bank details,** the newest first, on the number of your paper. Do not use the number that the portal shows. Open **Payouts**, the shop, **Bank details**. The owner reads out the account, and **Show number** gives the full one. Is the amount right too? On **Statement**, does somebody of you know each correction?
   - All is right: on **Overview**, press **Release hold**. Finance prepares the payment again.
   - The amount is wrong, or nobody knows a correction: leave the hold and tell the developers.
   - New details that wait are wrong: press **Refuse bank details**.
   - The details in use are wrong: press **Record bank details** with a new proof. An admin confirms them after the call. Then release the hold.

**In the next days**

9. Give the developers `~/emergency/before.dump`, the copy of the database. They compare it with the last backup from before, and the form of the database with a new, empty one. They look above all at coupons, wallets of customers and riders, rider rates, bank details, payouts and corrections of shops, and numbers of accounts. If you ever use an old backup, do part 2 again, because old sessions and accounts come back with it.
10. The developers put the new values into the files for this app in `/opt/stack/postgres/apps` and `/opt/stack/storage/apps`. A deploy takes a setting from them that is missing on GitHub.
11. `close_database` showed the locked users of the database. If a backup or a developer needs one, the developers give it a new password and unlock it.
12. Did the person see the whole text? Then the other apps need new secrets and a check of their accounts too. This guide does not cover the clinic.
13. When all this is done, a normal deploy was green, and three days have passed, type `delete_copies`. The copies have all numbers of your customers in them.

## Keys that you make at the providers

| Setting | What somebody can do with it | How to change it | The new one works when |
|---|---|---|---|
| `S3_ACCESS_KEY`, `S3_SECRET_KEY` | Read prescriptions, identity documents and photos | Make a new key at the storage. The files stay | An old prescription opens |
| `MEDMATE_SMS_API_KEY` | Send SMS in your name | At the SMS provider. The clinic can have the same key | You got a sign-in code after the start |
| `SPRING_MAIL_PASSWORD` | Send email in your name | At the mail provider. If it is wrong, emails wait 24 hours and are then lost | You got the email that confirms your address |
| `FCM_CREDENTIALS_JSON` | Send push messages in your name | In Firebase. It must stand in **one** line. Too long for the phone, so do it when you are together | **Channel health**, **Push**: "Last success" is after the start |
| `CASHFREE_SECRET` | Act for you at the payment provider. Online payment is switched off today | At the provider | Nobody can see it while online payment is off. Ask the developers |

**Never change `MEDMATE_DATA_KEY`.** With another key nobody can read the stored Aadhaar, PAN and bank numbers any more. The server has no function for a new key today. If the person knows this key and can have a copy of the database, ask the developers to build it.

## The second block

It needs the block of EMERGENCY.md first, in the same terminal. It changes nothing by itself.

<!-- For developers: after each change of this block, put the new result of `cksum <<< "$BLOCK"` into its last line. Otherwise the block says that it is damaged. -->

```bash
read -r -d '' BLOCK <<'END_OF_BLOCK'
E=~/emergency
APPS=~/medmate-applications
MAIN=pharmacy_crm_server
COMPOSE=/opt/stack/postgres/compose.yaml

part() { awk -v app="$1" '/^--- / { on = ($2 == app); next } on && NF' "$2"; }
value() { part "$MAIN" "$2" | sed -n "s/^$1=//p" | head -n 1; }
logins() {
  sed -n 's#^DATABASE_URL=[a-z:]*://\([^:@/]*\):\([^@]*\)@\(.*\)#\1 \2 \3#p' "$1"
  echo "$(value CATALOG_DATABASE_USERNAME "$1") $(value CATALOG_DATABASE_PASSWORD "$1") $(value CATALOG_DATABASE_URL "$1" | sed 's#.*://##; s/?.*//')"
}
names() {
  awk '/^--- / { app = $2; print; next }
    /^[A-Za-z_][A-Za-z0-9_]*=/ { empty = /=$/ ? " is empty" : ""; sub(/=.*/, ""); print app " " $0 empty; next }
    { print app " a line that is no setting" }' "$1" | sort
}
closed() { [ "$(one 'show listen_addresses')" = '' ] && [ "$(one 'select 1')" = 1 ]; }
restart_database() {
  docker compose -f "$COMPOSE" restart postgres > /dev/null 2>&1
  for i in $(seq 30); do sleep 1; [ "$(one 'select 1' 2> /dev/null)" = 1 ] && return; done
  echo 'STOP. The database does not start. Call the developers.'; return 1
}

prepare() (
  umask 077; cd ~ || exit 1
  if [ -e emergency ]; then
    echo "There is already a folder ~/emergency from $(date -r emergency/old.txt '+%d %b %Y, %H:%M')."
    read -rp 'Is it from now, or from an earlier emergency? Type now or earlier: ' WHEN
    [ "$WHEN" = earlier ] || { stopped 'The folder stays as it is. Go on with the next step.'; exit 1; }
    AWAY=emergency-old-$(date +%Y%m%d-%H%M%S)
    mv emergency "$AWAY" && echo "The old folder is now ~/$AWAY. Ask the developers before you delete it." || exit 1
  fi
  grep -q '^MEDMATE_DATA_KEY=.' "$SETTINGS" || { stopped 'The settings of the server are not here, or have no MEDMATE_DATA_KEY. Call the developers.'; exit 1; }
  rm -rf emergency.part; mkdir emergency.part && cp -Rp "$APPS/.secrets" emergency.part/old && cd emergency.part || exit 1
  for f in old/*.env; do
    echo "--- $(basename "$f" .env)"
    sed 's/^[[:space:]]*//' "$f" | grep -E '^[A-Za-z_][A-Za-z0-9_]*='
  done > old.txt
  awk -v main="$MAIN" -v jwt="$(openssl rand -hex 32)" -v token="$(openssl rand -hex 32)" '
    /^--- / { app = $2; print; if (app == main) print "ADMIN_BOOTSTRAP_TOKEN=" token; next }
    app == main && /^ADMIN_BOOTSTRAP_TOKEN=/ { next }
    app == main && /^JWT_SECRET=/ { $0 = "JWT_SECRET=" jwt }
    { print }' old.txt > new.txt
  for u in $(logins old.txt | cut -d ' ' -f 1 | sort -u); do
    awk -v user="$u" -v pass="$(openssl rand -hex 32)" -v catalog="$(value CATALOG_DATABASE_USERNAME old.txt)" '
      /^DATABASE_URL=/ && index($0, "://" user ":") { sub(/:[^:@\/]*@/, ":" pass "@") }
      /^CATALOG_DATABASE_PASSWORD=/ && user == catalog { $0 = "CATALOG_DATABASE_PASSWORD=" pass }
      { print }' new.txt > next.txt && mv next.txt new.txt
  done
  cd ~ && mv emergency.part emergency && echo 'DONE. The copies are in ~/emergency.' && grep '^---' emergency/new.txt
)

keys() {
  awk -F= -v want="$1" '/^--- / { app = substr($0, 5); next }
    FNR == NR { old[app $0]; next }
    /=$/ { next }
    { known = (app $0) in old }
    want == "new" { if (known) next; print "  " app, $1; next }
    /^VITE_|^MEDMATE_DATA_KEY|JWT/ { next }
    known && $1 ~ /KEY|SECRET|PASSWORD|TOKEN|CREDENTIALS/ { print "  " app, $1 }' "$E/old.txt" "$E/new.txt"
}
still_old() {
  STILL=$(keys old)
  [ -z "$STILL" ] || printf 'These are still the old ones. DO NOT DELETE these keys at the providers:\n%s\n' "$STILL"
}

check_text() (
  cd "$E" 2> /dev/null && [ -s old.txt ] && [ -s new.txt ] || { stopped 'There is no new.txt. Type prepare first.'; exit 1; }
  BAD=$(diff <(names old.txt) <(names new.txt) | grep '^[<>]' | grep -v "^> $MAIN ADMIN_BOOTSTRAP_TOKEN\$" | sed 's/^</Missing:/; s/^>/Too much:/')
  [ "$(value MEDMATE_DATA_KEY old.txt)" = "$(value MEDMATE_DATA_KEY new.txt)" ] || BAD="$BAD
MEDMATE_DATA_KEY is not the old one. Take the line from ~/emergency/old.txt."
  [ -z "$BAD" ] || { stopped 'Repair ~/emergency/new.txt:'; echo "$BAD"; exit 1; }
  echo 'GOOD. These settings are new:'; keys new; still_old
)

close_database() (
  umask 077
  check_text > /dev/null || { stopped 'Type check_text and repair the text first.'; exit 1; }
  [ "$(grep -c '^DATABASE_URL=' "$E/new.txt")" = "$(($(logins "$E/new.txt" | wc -l) - 1))" ] || { stopped 'A line DATABASE_URL in new.txt has another form than the example. Call the developers.'; exit 1; }
  logins "$E/new.txt" | awk '$2 ~ /[^A-Za-z0-9]/ || NF < 3 { bad = 1 } END { exit bad }' || { stopped 'A database password in new.txt may have only letters and digits.'; exit 1; }
  docker stop "$SERVER" > /dev/null
  if closed; then :; else
    one "alter system set listen_addresses = ''" && restart_database || exit 1
    closed || { echo 'STOP. The database is still open for others. Call the developers.'; exit 1; }
  fi
  if [ ! -s "$E/before.dump" ]; then
    docker compose -f "$COMPOSE" exec -T postgres pg_dump -U postgres -Fc -d "$DB" < /dev/null > "$E/before.part" && mv "$E/before.part" "$E/before.dump" || { echo 'STOP. The database could not be copied. Is the disk full? Call the developers.'; exit 1; }
  fi
  KNOWN=$(logins "$E/new.txt" | cut -d ' ' -f 1 | sort -u | sed "s/.*/'&'/" | paste -sd , -)
  one "select rolname || case when rolsuper then ' WITH ALL RIGHTS' else '' end from pg_roles where rolcanlogin and rolname <> 'postgres' and rolname not in ($KNOWN)" >> "$E/locked.txt"
  {
    echo "set log_statement = 'none'; set log_min_error_statement = panic; begin;"
    echo "select format('alter role %I nologin', rolname) from pg_roles where rolcanlogin and rolname <> 'postgres' and rolname not in ($KNOWN) \\gexec"
    echo "alter role postgres password '$(openssl rand -hex 32)';"
    logins "$E/new.txt" | awk '{ print "alter role \"" $1 "\" login password \047" $2 "\047;" }'
    echo 'commit;'
  } | db || { echo 'STOP. The passwords were not changed. Call the developers.'; exit 1; }
  : > "$E/new-passwords"
  echo "DONE. The database is closed. The copy has $(wc -c < "$E/before.dump") bytes. Locked users of the database:"
  sort -u "$E/locked.txt"
  echo 'Users with all rights who can still sign in:'
  one 'select rolname from pg_roles where rolsuper and rolcanlogin'
)

look() (
  known=$(cat "$APPS/apps/$MAIN"/src/main/resources/db/*/*.sql | sed 's/--.*//' | tr -s '[:space:]' ' ' | grep -oiE 'create (or replace )?(constraint )?(trigger|function) [a-z0-9_]+' | awk '{ print tolower($(NF - 1)), tolower($NF) }' | sort -u)
  [ -n "$known" ] || { stopped 'The files of the server are not here. Call the developers.'; exit 1; }
  echo '== Hidden helpers'
  FOUND=$(for d in "$DB" "$(sed -n 's#^CATALOG_DATABASE_URL=.*/\([^/?]*\).*#\1#p' "$SETTINGS")"; do
    one "select 'trigger ' || tgname from pg_trigger where not tgisinternal
      union all select 'function ' || proname from pg_proc p where pronamespace not in ('pg_catalog'::regnamespace, 'information_schema'::regnamespace) and not exists (select 1 from pg_depend d where d.objid = p.oid and d.deptype = 'e')
      union all select 'event trigger ' || evtname from pg_event_trigger
      union all select 'rule ' || rulename from pg_rules where schemaname <> 'pg_catalog'
      union all select 'folder of tables ' || nspname from pg_namespace where left(nspname, 3) <> 'pg_' and nspname not in ('public', 'information_schema')
      union all select 'trigger that is switched off ' || tgname from pg_trigger where not tgisinternal and tgenabled <> 'O'
      union all select 'setting ' || array_to_string(setconfig, ' ') from pg_db_role_setting" "$d" || echo "The database $d could not be read"
  done | sort -u | grep -vxF "$known")
  if [ -z "$FOUND" ]; then echo 'GOOD. None found.'; else echo 'Call the developers before you go on. These are not from MedMate:'; echo "$FOUND"; fi
  echo; echo '== Admins and staff'; people
  echo; echo '== Shops with their employees'
  db <<'SQL'
select p.name as shop, a.phone, a.display_name as name, case when a.id = p.owner_account_id then 'owner' else 'employee' end as who, case when a.disabled then 'no, disabled' else 'YES' end as can_enter
from pharmacy p join account a on a.id = p.owner_account_id or a.id in (select account_id from pharmacy_membership m where m.pharmacy_id = p.id) order by 1, 4 desc, 2;
SQL
  echo; echo '== Riders'
  db <<'SQL'
select a.phone, coalesce(r.name, a.display_name) as name, r.verification_status as state, case when a.disabled then 'no, disabled' else 'YES' end as can_enter
from account a left join rider_profile r on r.account_id = a.id where a.account_type = 'rider' order by 2;
SQL
)

clean() (
  [ -e "$E/new-passwords" ] && closed || { stopped 'Type close_database first.'; exit 1; }
  read -rp 'Number of the person who caused this, or the word nobody: ' CAUSE
  CAUSE=${CAUSE//[ -]/}; CAUSE=${CAUSE#+91}
  [[ $CAUSE =~ ^([6-9][0-9]{9}|nobody)$ ]] || { stopped 'Type a mobile number with ten digits, or nobody.'; exit 1; }
  read -rp 'Numbers of ALL admins and staff who may come in, with a space between them, or the word none: ' LIST
  MAY="'none'"
  if [ "$LIST" != none ]; then
    [ -n "$LIST" ] || { stopped 'You typed no number.'; exit 1; }
    for n in $LIST; do
      n=${n#+91}
      [[ $n =~ ^[6-9][0-9]{9}$ ]] || { stopped "$n is not a mobile number with ten digits."; exit 1; }
      [ "$n" != "$CAUSE" ] || { stopped "$n is the person who caused this. Type clean again, and leave this number out."; exit 1; }
      [ -n "$(one "select 1 from account where phone = '+91$n' and account_type in ('admin', 'staff') and not disabled and (suspended_until is null or suspended_until < now())")" ] ||
        { stopped "$n is not in the list, or not with YES. Put this person right with change_number. Then type clean again."; exit 1; }
      MAY="$MAY, '+91$n'"
    done
  fi
  db <<SQL || { stopped 'Call the developers.'; exit 1; }
begin;
delete from refresh_session;
delete from otp_challenge;
delete from otp_dispatch;
delete from recovery_code;
delete from pin_credential;
delete from device_push_token;
update approval_request set state = 'expired', decided_at = now() where state = 'waiting';
update account set disabled = true, suspended_until = null where account_type in ('admin', 'staff') and not disabled and phone not in ($MAY);
update support_case set status = 'waiting', assignee_id = null where status = 'open' and assignee_id in (select id from account where disabled);
commit;
SQL
  LEFT=$(one "select (select count(*) from refresh_session) + (select count(*) from otp_challenge) + (select count(*) from recovery_code) + (select count(*) from pin_credential) + (select count(*) from approval_request where state = 'waiting')
    + (select count(*) from account where account_type in ('admin', 'staff') and not disabled and phone not in ($MAY))")
  [ "$LEFT" = 0 ] || { echo 'STOP. Something put the old state back. That is a hidden helper. Leave the server off and call the developers.'; exit 1; }
  : > "$E/cleaned"
  echo 'DONE. Nobody is signed in. Only the people with YES can sign in:'; people
  [ -n "$(one "select 1 from account where account_type = 'admin' and not disabled limit 1")" ] || echo 'No admin is in the list. Type make_admin as soon as the server runs.'
)

clean_payments() (
  [ -e "$E/cleaned" ] && closed || { stopped 'It works only after clean and before start_server.'; exit 1; }
  clean_shops; echo; clean_cashouts
)
clean_shops() {
  echo '== Shops'
  if db <<'SQL'
begin;
insert into payout_hold (id, pharmacy_id, source, reason_code, note, strict, set_at)
  select gen_random_uuid(), pharmacy_id, 'staff', 'bank_check', 'Emergency: call the owner and compare the bank details', false, now()
  from pharmacy_bank_change where state in ('waiting', 'confirmed') group by pharmacy_id on conflict do nothing;
update pharmacy_payment set status = 'withdrawn', withdrawn_at = now(), withdrawn_reason = 'Emergency: every payment that had not left was withdrawn' where status in ('prepared', 'approved');
update pharmacy_payout set payment_id = null where payment_id in (select id from pharmacy_payment where status = 'withdrawn');
update payout_correction set payment_id = null where payment_id in (select id from pharmacy_payment where status = 'withdrawn');
commit;
\echo Bank details. Call each owner:
select p.name as shop, case b.state when 'waiting' then 'NEW, waits' else 'in use' end as details, to_char(b.changed_at at time zone 'Asia/Kolkata', 'YYYY-MM-DD HH24:MI') as recorded,
  r.phone || coalesce(' ' || r.display_name, '') || case when r.disabled then ', out now' else '' end as by, d.phone || coalesce(' ' || d.display_name, '') || case when d.disabled then ', out now' else '' end as agreed
from (select distinct on (pharmacy_id, state) * from pharmacy_bank_change where state in ('waiting', 'confirmed') order by pharmacy_id, state, decided_at desc) b
join pharmacy p on p.id = b.pharmacy_id join account r on r.id = b.changed_by left join approval_request q on q.id = b.approval_id and b.state = 'confirmed' left join account d on d.id = q.decided_by order by b.changed_at desc;
\echo Sent to the bank already. Look at the statement of the bank:
select p.name as shop, y.total as amount, to_char(y.sent_at at time zone 'Asia/Kolkata', 'YYYY-MM-DD HH24:MI') as sent, a.phone || coalesce(' ' || a.display_name, '') as by
from pharmacy_payment y join pharmacy p on p.id = y.pharmacy_id left join account a on a.id = y.sent_by where y.status = 'sent' order by y.sent_at desc;
SQL
  then echo "DONE. Shops on hold: $(one 'select count(distinct pharmacy_id) from payout_hold where payout_id is null and released_at is null'). Payments that can leave: $(one "select count(*) from pharmacy_payment where status in ('prepared', 'approved')"), must be 0."
  else echo 'STOP. The payments of the shops are not as this guide knows them. The person is out in any case, so go on. Pay no shop before the developers looked at the payments.'; fi
}
clean_cashouts() {
  echo '== Cash-outs of riders'
  FORM=$(one "select string_agg(column_name, ' ' order by column_name collate \"C\") || (select ' ' || pg_get_constraintdef(oid) from pg_constraint where conname = 'rider_cashout_status' and conrelid = 'rider_cashout'::regclass) from information_schema.columns where table_schema = 'public' and table_name = 'rider_cashout'" 2> /dev/null)
  KNOWN="account_holder account_id account_number amount approval_id approved_at bank_change_id created_at decided_at decided_by id ifsc payout_kind status upi_id CHECK ((status = ANY (ARRAY['requested'::text, 'paid'::text, 'rejected'::text])))"
  if [ "$FORM" = "$KNOWN" ] && one "update rider_cashout set approved_at = null where status = 'requested' and approved_at is not null"
  then echo 'DONE. Each cash-out needs a new approval.'
  else echo 'STOP. The cash-outs are not as this guide knows them, and nothing was changed in them. The person is out in any case, so go on. Pay no rider before the developers looked at the cash-outs.'; fi
}

start_server() (
  umask 077
  if [ ! -e "$E/cleaned" ]; then
    sure 'clean did not say DONE, so the person may still come in. Start all the same?' || exit 1
    if [ ! -e "$E/new-passwords" ]; then
      one 'alter system reset listen_addresses' || exit 1
      if closed; then restart_database || exit 1; fi
      docker start "$SERVER" > /dev/null && echo 'DONE. The server starts as it was, with the old secrets. Wait two minutes and type test_server.'; exit
    fi
  fi
  check_text > /dev/null || { stopped 'Type check_text and repair the text first.'; exit 1; }
  if closed; then
    one 'alter system reset listen_addresses' && restart_database || exit 1
    if closed; then echo 'STOP. The database is still closed for the apps. Call the developers.'; exit 1; fi
  fi
  logins "$E/new.txt" | while read -r u p where; do
    docker compose -f "$COMPOSE" exec -T postgres psql -X -qAt "postgres://$u:$p@$where" -c 'select 1' < /dev/null > /dev/null || { echo "STOP. The user $u cannot open the database. Type close_database, and then start_server again."; exit 1; }
  done || exit 1
  for app in $(sed -n 's/^--- //p' "$E/new.txt"); do
    f="$APPS/.secrets/$app.env"; c="$APPS/apps/$app/.medmate/compose.yaml"
    part "$app" "$E/new.txt" > "$f.next"
    if [ "$app" = "$MAIN" ] || ! cmp -s "$f.next" "$f"; then
      mv "$f.next" "$f"
      if [ -e "$c" ]; then echo "Starting $app"; docker compose -p "$app" -f "$c" --env-file "$f" up -d --no-build --pull never 2>&1 | tail -n 1; fi
    else rm -f "$f.next"; fi
  done
  echo 'Waiting for the server, up to 5 minutes'
  for i in $(seq 100); do
    if curl -s -m 5 "http://$(docker inspect -f '{{.NetworkSettings.Networks.web.IPAddress}}' "$SERVER"):8082/actuator/health" | grep -q '"UP"'; then check_server; exit; fi
    sleep 3
  done
  echo 'STOP. The server does not run. The database is clean and nothing is lost. Tell the developers these lines:'
  docker logs --tail 300 "$SERVER" 2>&1 | grep -oE '[A-Z_0-9]+ (is required in production|must be [a-z0-9 ]+)|password authentication failed for user ..[A-Za-z0-9_]+|Could not resolve placeholder .[A-Z_]+' | sort -u
  exit 1
)

check_server() (
  umask 077
  [ -e "$E/new-passwords" ] || { stopped 'Type close_database first.'; exit 1; }
  if [ "$(value MEDMATE_DATA_KEY "$E/old.txt")" != "$(sed -n 's/^MEDMATE_DATA_KEY=//p' "$SETTINGS")" ]; then
    docker stop "$SERVER" > /dev/null; [ -e "$E/wrong-key.env" ] || cp "$SETTINGS" "$E/wrong-key.env"
    echo 'STOP. The server ran with a wrong MEDMATE_DATA_KEY, so it is off now. Type start_server. Tell the developers: numbers that were stored meanwhile need the key in ~/emergency/wrong-key.env.'; exit 1
  fi
  [ -z "$(part "$MAIN" "$E/new.txt" | grep -vxFf "$SETTINGS")" ] || { echo 'STOP. The settings of the server are not those of new.txt. Type start_server.'; exit 1; }
  NEW=$(ask enable test "$(value ADMIN_BOOTSTRAP_TOKEN "$E/new.txt")" | tail -n 1)
  OLD=$(value ADMIN_BOOTSTRAP_TOKEN "$E/old.txt")
  OLD=$(ask enable test "${OLD:-none}" | tail -n 1)
  case $NEW$OLD in
    400401) echo 'DONE. The server runs, the new secrets work, and the old ones do not.'; docker inspect -f 'Image: {{.Config.Image}}' "$SERVER"; still_old ;;
    *429*) echo 'STOP. Too many tries. Wait 15 minutes and type check_server.'; exit 1 ;;
    000*) echo 'STOP. The server does not run. Type start_server.'; exit 1 ;;
    *) echo 'STOP. The server still runs with the old secrets. Type start_server.'; exit 1 ;;
  esac
)

delete_copies() (
  [ -e "$E/cleaned" ] || { stopped 'The work is not finished, or there are no copies.'; exit 1; }
  [ -n "$(find "$E/cleaned" -mtime +2)" ] || { stopped 'It is too early. Keep the copies for at least three days.'; exit 1; }
  [ -e "$E/wrong-key.env" ] && { stopped 'The developers still need wrong-key.env. They delete it when they are done.'; exit 1; }
  grep '^MEDMATE_DATA_KEY=' "$SETTINGS" || exit 1
  sure 'Is exactly this line on your paper, are the developers done with the copy, and was a normal deploy green?' || exit 1
  rm -rf "$E" && echo 'DONE. The copies are deleted.'
)

if [ "$(type -t change_number)" = function ] && [ -n "$DB" ]; then echo 'READY for the secrets.'; else echo 'STOP. Nothing was changed. Paste the block of EMERGENCY.md first, and then this one again.'; fi
END_OF_BLOCK
if [ "$(cksum <<< "$BLOCK")" = '4167096190 19183' ]; then eval "$BLOCK"; else echo 'STOP. Nothing was changed. The block arrived damaged. Paste it again.'; fi
```
