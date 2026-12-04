import { getAuthState, subscribe } from "../auth/auth-state.js";
import { initManagementShell } from "../management/management-shell.js";

const { workspaceRole, workspaceActive } = document.body.dataset;

let dispose = () => {};

function render({ status, user }) {
  dispose();
  if (status === "authenticated" && user?.role === workspaceRole) {
    dispose = initManagementShell({ role: workspaceRole, active: workspaceActive });
  }
}

// auth-init owns session verification. A second verification can publish
// another revision after chat has started and tear down a valid thread.
const unsubscribe = subscribe(render);
render(getAuthState());
window.addEventListener("pagehide", () => {
  unsubscribe();
  dispose();
}, { once: true });
