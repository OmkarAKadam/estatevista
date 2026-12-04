import { getAuthRevision } from "../auth/auth-state.js";
import { apiRequest } from "../core/api.js";
import { element } from "./dom.js";
import { UUID_PATTERN } from "./property-api.js";

// The account directory is owner-only. Any administrator can continue to
// enter an agent ID and let the assignment endpoint validate eligibility.
export async function attachActiveAgentPicker(input) {
  if (!input) return;
  const revision = getAuthRevision();
  const candidates = [];
  try {
    let page = 0;
    let hasNext;
    do {
      const response = await apiRequest("/admin/users?role=AGENT&status=ACTIVE&size=50&page=" + page);
      if (!input.isConnected || revision !== getAuthRevision()) return;
      candidates.push(...response.data.filter((user) =>
        user.role === "AGENT" && user.accountStatus === "ACTIVE" && UUID_PATTERN.test(user.id)
      ));
      page += 1;
      hasNext = response.meta?.hasNext === true;
    } while (hasNext);
  } catch {
    return;
  }
  if (!candidates.length) return;

  const select = element("select", {
    className: "form-select",
    attributes: { "aria-label": "Choose an active agent" }
  }, [
    element("option", { value: "", text: "Choose an active agent" }),
    ...candidates.map((user) => element("option", {
      value: user.id, text: [user.firstName, user.lastName].filter(Boolean).join(" ") + " · " + user.email
    }))
  ]);
  select.value = candidates.some(({ id }) => id === input.value) ? input.value : "";
  select.addEventListener("change", () => {
    if (!select.value) return;
    input.value = select.value;
    input.dispatchEvent(new Event("input", { bubbles: true }));
  });
  input.addEventListener("input", () => {
    select.value = candidates.some(({ id }) => id === input.value) ? input.value : "";
  });
  input.after(select);
}
