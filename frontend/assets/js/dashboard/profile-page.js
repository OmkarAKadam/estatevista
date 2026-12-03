import { apiRequest } from "../core/api.js";
import { el, button, errorMessage, formProfile, panel, profileFields, statusRegion } from "./ui.js";

export async function mountProfile(context) {
  const { data } = await apiRequest("/users/me", { signal: context.signal });
  if (!context.active()) return;
  const status = statusRegion();
  const submit = button("Save profile", null, { primary: true, submit: true });
  const form = el("form", { className: "stage-form", attributes: { method: "post" } }, [
    ...profileFields(data), submit, status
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
    status.textContent = "Saving…";
    try {
      await apiRequest("/users/me", { method: "PATCH", body: JSON.stringify(body), signal: context.signal });
      if (context.active()) status.textContent = "Profile saved.";
    } catch (error) {
      if (!context.active()) return;
      if (error.status === 401 || error.status === 403) context.fail(error);
      else status.textContent = errorMessage(error);
    } finally {
      if (context.active()) submit.disabled = false;
    }
  });
  context.show(panel("Account details", [el("p", { text: data.email }), form]));
}
