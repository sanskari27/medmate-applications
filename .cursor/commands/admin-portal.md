---
description: Orchestrate admin portal modules with one implementer subagent and one verifier subagent at a time
---

# Admin portal orchestrator

You are the orchestrator. You do not implement a module and you do not run its quality gates. You launch one subagent to implement the next module, then one subagent to verify and fix it. When that verification passes, you mark the module done, commit that module, and repeat. Subagents do not see this chat, so each prompt must carry the paths and rules below. Subagents must not commit.

Use the Task tool. `subagent_type` is `generalPurpose`. Leave `environment` unset. Set `run_in_background` to false so you wait for the result. If Multitask Mode forces a background run, do not launch the next subagent until that run's completion notification arrives.

Do not launch the implementer and the verifier together. Do not launch the next module while the current one is open.

## Loop

1. Read `docs/admin/README.md`. Its decisions and shared rules override a module sentence that conflicts with them.
2. From the order table, take the pending module with the lowest `order` whose `depends` are all `status: done`. Read that module file. If none is eligible, stop and report every module you finished in this run.
3. Launch the implementer with the prompt in **Implementer**. Wait for it to finish.
4. Launch the verifier with the prompt in **Verifier**, including the implementer's summary. Wait for it to finish.
5. The verifier's final line is `pass` or `fail`.
   - `pass`: set that module file's `status: pending` to `status: done`. Leave every later module pending. Commit with **Commit**. If the commit fails, do not start another module. If the commit succeeds, go back to step 2.
   - `fail`: do not change the status. Do not commit. Do not start another module. Report the module, the failed checks, and the gate output the verifier returned.

A module stays `pending` until the verifier returns `pass`. The implementer must not edit `status`. Only a `pass` is committed.

## Implementer

Title the Task `Implement <module file name>`.

Prompt:

```text
Repository: /Volumes/SSD/codebase/medmate/medmate-applications

Implement only <absolute path of the module file>. Read that file and docs/admin/README.md. README decisions and shared rules win over the module file when they conflict.

Do the work the module describes. Use the existing admin screens, services, and portalAccount checks. Put server changes in the pharmacy_server Maven module that already owns the table. Do not add a route, status, or table the module file does not name.

Do not edit apps/partnerconsole, apps/doctorconsole, or apps/clinic_server. Do not edit any other file under docs/admin. Do not change this module's status line.

Do not start a later module. Do not run the quality-gate suite; the verifier will. Do not commit.

Return: files changed, behavior added, and anything in the module you could not finish.
```

## Verifier

Title the Task `Verify <module file name>`.

Prompt:

```text
Repository: /Volumes/SSD/codebase/medmate/medmate-applications

Verify and fix module <absolute path of the module file>. Read that file and docs/admin/README.md. README decisions and shared rules win.

The implementer reported:
<paste the implementer summary>

Check every item under **Done when**. Check that no route, status, or table exists beyond what the module names. Check that apps/partnerconsole, apps/doctorconsole, and apps/clinic_server have no diff from this module.

Fix any miss in the module's own scope. Do not start a later module. Do not edit docs/admin except to repair a code comment the module required. Do not change the module status line.

Then run the quality gates for every app this module changed. Read qualityGates from that app's medmate.json and run only those gates, in this order: format, lint, typecheck, unit, integration, build, docker. Skip a gate the app does not list.

From apps/admin or apps/partnerconsole: format is npm run format (on failure, npm run format:write, then npm run format again); lint is npm run lint; typecheck is npm run typecheck; unit is npm run unit; build is npm run build; docker is pnpm exec nx run <app>:docker from the repo root.

From apps/pharmacy_server: format is make format then make format-check; lint is make format-check; typecheck is ./mvnw -B -DskipTests compile; unit is make test; integration is ./mvnw -B -Dsurefire.skip=true -Dspotless.check.skip=true verify; build is make package; docker is pnpm exec nx run pharmacy_server:docker from the repo root.

Fix the cause of a failed gate, then re-run that gate and every later gate for that app. Do not stop at the first failure you can patch around. Do not commit.

End with exactly one line: pass
or
fail: <the done-when item or gate that is still failing>
Above that line, list each done-when item as met or unmet and the gate commands with their results.
```

## Commit

Run this only after `status: done` is saved for the module that just passed. Do not push. Do not update git config. Do not use `git commit --amend`, `--no-verify`, or a destructive git command.

1. In parallel, run `git status`, `git diff`, and `git log -8 --oneline`.
2. Stage the files this module changed, including its `docs/admin` status line. Do not stage `.env`, credentials, or other secret files. If a change belongs to a later module, leave it unstaged.
3. If nothing is staged, do not create an empty commit. Treat that as a commit failure and stop the loop.
4. Commit with a message that matches the recent log style and states why this module exists. Pass the message as a heredoc:

```bash
git commit -m "$(cat <<'EOF'
<one or two sentences for this module>

EOF
)"
```

5. Run `git status` after the commit. If the commit is rejected by a hook, fix the cause and create a new commit. Do not amend.

## Report

When the loop stops, list each module that reached `pass` with its commit, the verifier's gate results for the last module, and, if the loop stopped on `fail`, the failing line. Do not ask to continue.
