const STATUSES = {
  ACTIVE: [["INACTIVE", "Deactivate"], ["SUSPENDED", "Suspend"]],
  INACTIVE: [["ACTIVE", "Activate"]],
  SUSPENDED: [["ACTIVE", "Reactivate"]]
};

export function accountActions(account, actorId) {
  const actions = [{ label: "Edit profile", method: "PATCH", suffix: "", kind: "profile" }];
  if (account.id === actorId) return actions;
  for (const [status, label] of STATUSES[account.accountStatus] ?? []) {
    actions.push({ label, suffix: "/status", method: "PATCH", body: { status } });
  }
  if (account.role === "AGENT" || (account.role === "ADMIN" && !account.owner)) {
    const role = account.role === "AGENT" ? "ADMIN" : "AGENT";
    actions.push({ label: role === "ADMIN" ? "Change role to administrator" : "Change role to agent",
      suffix: "/role", method: "PATCH", body: { role } });
  }
  if (account.role === "ADMIN" && (account.owner || account.accountStatus === "ACTIVE")) {
    actions.push({ label: account.owner ? "Revoke owner capability" : "Grant owner capability",
      suffix: "/owner", method: "PATCH", body: { owner: !account.owner } });
  }
  if (account.accountStatus === "INACTIVE") {
    actions.push({ label: "Reissue activation token", suffix: "/activation", method: "POST" });
  }
  return actions;
}
