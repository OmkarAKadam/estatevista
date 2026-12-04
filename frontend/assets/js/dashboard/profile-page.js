import { apiRequest } from "../core/api.js";
import { ROLE_NAMES } from "./navigation.js";
import { el, button, errorMessage, formProfile, labelKey, panel, profileFields, statusRegion } from "./ui.js";

export async function mountProfile(context) {
  const { data } = await apiRequest("/users/me", { signal: context.signal });
  if (!context.active()) return;
  const status = statusRegion();
  const submit = button("Save profile", null, { primary: true, submit: true });
  let saved = { ...data };
  const identity = el("p", { className: "workspace-profile__name" });
  function updateIdentity() {
    identity.textContent = [saved.firstName, saved.lastName].filter(Boolean).join(" ");
  }
  updateIdentity();
  function revert() {
    for (const name of ["firstName", "lastName", "phone"]) {
      form.elements[name].value = saved[name] ?? "";
    }
    status.textContent = "";
  }
  const cancel = button("Cancel changes", revert);
  const form = el("form", { className: "stage-form", attributes: { method: "post" } }, [
    ...profileFields(saved), el("div", { className: "stage-actions" }, [submit, cancel]), status
  ]);
  form.addEventListener("submit", async (event) => {
    event.preventDefault();
    if (submit.disabled || !context.active()) return;
    const body = formProfile(form);
    if (!body.firstName || !body.lastName) {
      status.textContent = "Enter your first and last name.";
      return;
    }
    submit.disabled = true;
    cancel.disabled = true;
    status.textContent = "Saving…";
    try {
      const { data: updated } = await apiRequest("/users/me", {
        method: "PATCH", body: JSON.stringify(body), signal: context.signal
      });
      if (context.active()) {
        saved = { ...body, ...updated };
        updateIdentity();
        status.textContent = "Profile saved.";
      }
    } catch (error) {
      if (!context.active()) return;
      if (error.status === 401 || error.status === 403) context.fail(error);
      else status.textContent = errorMessage(error);
    } finally {
      if (context.active()) {
        submit.disabled = false;
        cancel.disabled = false;
      }
    }
  });
  const details = [
    ["Email", data.email], ["Role", ROLE_NAMES[context.user.role]],
    ["Account status", labelKey(data.accountStatus ?? context.user.accountStatus)]
  ];
  context.show(el("div", { className: "workspace-profile" }, [
    panel("Personal information", [form]),
    panel("Account details", [identity, el("dl", {}, details.map(([name, value]) => el("div", {}, [
      el("dt", { text: name }), el("dd", { text: value })
    ])))])
  ]));
}
