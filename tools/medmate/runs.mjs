export function newerRunOwnsDeploy(current, runs) {
  const id = BigInt(current);
  return runs.some((run) => {
    if (BigInt(run.databaseId) <= id) return false;
    if (run.status === "queued" || run.status === "in_progress") return true;
    return run.status === "completed" && run.conclusion === "success";
  });
}
