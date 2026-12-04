import { describeChatError } from "../chat/chat-format.js";
import { createConversation, replyToInquiry } from "../chat/chat-service.js";
import { safeImageUrl } from "../management/dom.js";
import { node } from "./inquiry-view.js";

export function inquiryThread(threads, detail, role) {
  return threads.find((thread) => thread.propertyId === detail.propertyId &&
    thread.buyerId === detail.buyerId &&
    (role === "BUYER" || thread.assignedAgentId === detail.assignedAgentId));
}

function threadHref(role, thread) {
  return `/dashboard/${role.toLowerCase()}/conversation.html?id=${encodeURIComponent(thread.conversationId)}`;
}

export async function mountInquiryContact({ role, detail, contact, propertyContext, property, lookup, current }) {
  const title = node("h3", { text: detail.propertyTitle || "Property unavailable" });
  const assignedAgent = role === "BUYER"
    ? node("p", { text: detail.assignedAgentName ? "Assigned agent · " + detail.assignedAgentName : "Agent name unavailable" })
    : null;
  const propertyInfo = node("div", {}, [title, assignedAgent]);
  propertyContext.append(propertyInfo);
  const updateProperty = property.then((listing) => {
    if (!listing || !current()) return listing;
    if (listing.primaryImageUrl) {
      propertyContext.prepend(node("img", {
        attributes: { src: safeImageUrl(listing.primaryImageUrl), alt: "", width: 96, height: 72 }
      }));
    }
    const agent = listing.primaryAgent;
    if (agent?.id === detail.assignedAgentId) {
      const name = [agent.firstName, agent.lastName].filter(Boolean).join(" ");
      if (name && assignedAgent) assignedAgent.textContent = "Assigned agent · " + name;
    }
    propertyInfo.append(node("a", {
      text: "View listing", attributes: { href: "/property-details.html?id=" + encodeURIComponent(detail.propertyId) }
    }));
    return listing;
  });
  if (role === "ADMIN") return;

  const feedback = node("p", { attributes: { role: "status" } });
  const controls = node("div", { className: "stage-actions" });
  contact.append(node("h3", { text: "Conversation" }), controls, feedback);

  if (role === "AGENT") {
    const reply = node("button", { className: "btn btn-primary", text: "Reply to inquiry", type: "button" });
    controls.append(reply);
    reply.addEventListener("click", async () => {
      if (reply.disabled || !current()) return;
      reply.disabled = true;
      feedback.textContent = "Opening conversation…";
      const result = await replyToInquiry(detail.id);
      if (!current()) return;
      if (result.ok) {
        window.location.assign(threadHref(role, result.data));
        return;
      }
      const messages = {
        conflict: "This property already has a conversation with a different agent. Only that agent can access the thread.",
        not_found: "Messaging is unavailable for this inquiry. Check the listing’s publication, assignment, and account status."
      };
      feedback.textContent = messages[result.reason] ?? describeChatError(result.reason);
      reply.disabled = ["conflict", "not_found", "auth", "forbidden"].includes(result.reason);
    });
    return;
  }

  function offerThread(thread) {
    const reassigned = thread.assignedAgentId !== detail.assignedAgentId;
    controls.replaceChildren(node("a", {
      className: "btn btn-primary",
      text: reassigned ? "Open existing property conversation" : "Open conversation",
      attributes: { href: threadHref(role, thread) }
    }));
    feedback.textContent = reassigned ? "The existing conversation is with a different agent." : "";
  }

  async function load() {
    controls.replaceChildren();
    feedback.textContent = "Checking conversation availability…";
    const result = await lookup();
    if (!current()) return;
    if (!result.ok) {
      feedback.textContent = describeChatError(result.reason);
      const retry = node("button", { className: "btn btn-outline-secondary", type: "button", text: "Retry conversation lookup" });
      retry.addEventListener("click", load);
      controls.append(retry);
      return;
    }
    const existing = inquiryThread(result.data, detail, role);
    if (existing) {
      offerThread(existing);
      return;
    }
    const listing = await updateProperty;
    if (!current()) return;
    if (listing?.primaryAgent?.id !== detail.assignedAgentId) {
      feedback.textContent = listing
        ? "The listing’s current agent differs from the agent assigned to this inquiry."
        : "A new conversation is unavailable for this listing.";
      return;
    }
    feedback.textContent = "Continue with the agent in Messages.";
    const start = node("button", { className: "btn btn-primary", type: "button", text: "Message agent" });
    start.addEventListener("click", async () => {
      if (start.disabled || !current()) return;
      start.disabled = true;
      feedback.textContent = "Opening conversation…";
      const created = await createConversation(detail.propertyId);
      if (!current()) return;
      if (!created.ok) {
        feedback.textContent = created.reason === "not_found"
          ? "Messaging is unavailable for this listing. Its status or assignment may have changed."
          : describeChatError(created.reason);
        start.disabled = false;
        return;
      }
      if (created.data.assignedAgentId === detail.assignedAgentId) {
        window.location.assign(threadHref(role, created.data));
      } else {
        offerThread(created.data);
        controls.querySelector("a").focus();
      }
    });
    controls.append(start);
  }
  await load();
}
