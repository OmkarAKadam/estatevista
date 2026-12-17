import { labelKey } from "../dashboard/ui.js";
/**
 * Stage 4.7 property list page.
 *
 * Renders the approved admin/agent list endpoints, applies only supported
 * filters, and drives the approved lifecycle and archive endpoints. All
 * untrusted values are inserted with textContent through dom.js helpers.
 */

import {
  MANAGEMENT_PAGE_SIZE,
  ROLES,
  STATUS_FILTERS,
  listingTypeLabel,
  isConsequentialTransition,
  permittedTransitions,
  statusLabel,
  transitionLabel
} from "./constants.js";
import {
  archiveProperty,
  changePropertyStatus,
  getCategories,
  getProperty,
  listAdminProperties,
  listAgentProperties
} from "./property-api.js";
import {
  confirmDialog,
  handleApiError,
  initManagementShell,
  messageForError,
  requireManagementRole,
  showAccessDenied,
  toast
} from "./management-shell.js";
import {
  clear,
  element,
  formatArea,
  formatPrice,
  query,
  safeImageUrl,
  statusBadge
} from "./dom.js";
import { createPropertyTableActions } from "./property-table.js";

const pageBody = document.body;
const declaredRole = pageBody.dataset.managementRole === ROLES.AGENT ? ROLES.AGENT : ROLES.ADMIN;
const isAdmin = declaredRole === ROLES.ADMIN;

const refs = {
  content: query("[data-management-content]"),
  filters: query("[data-list-filters]"),
  reset: query("[data-list-reset]"),
  loading: query("[data-list-loading]"),
  error: query("[data-list-error]"),
  table: query("[data-list-table]"),
  tbody: query("[data-list-body]"),
  records: query("[data-list-records]"),
  empty: query("[data-list-empty]"),
  summary: query("[data-list-summary]"),
  pagination: query("[data-list-pagination]"),
  paginationSummary: query("[data-pagination-summary]"),
  prev: query("[data-page-prev]"),
  next: query("[data-page-next]"),
  statusFilter: query("#filterStatus"),
  categoryFilter: query("#filterCategory"),
  keywordFilter: query("#filterKeyword"),
  cityFilter: query("#filterCity"),
  agentFilter: query("#filterAgent")
};

const state = {
  role: declaredRole,
  page: 0,
  rows: [],
  meta: null
};

function showElement(node, visible) {
  if (node) {
    node.hidden = !visible;
  }
}

function showListError(message) {
  if (!refs.error) {
    return;
  }
  const retry = element("button", { className: "btn btn-outline-secondary btn-sm", type: "button", text: "Try again" });
  retry.addEventListener("click", loadList);
  refs.error.replaceChildren(element("p", { text: message }), retry);
  showElement(refs.error, true);
}

function clearListError() {
  if (refs.error) {
    refs.error.textContent = "";
    showElement(refs.error, false);
  }
}

function setBusy(busy) {
  if (refs.content) {
    refs.content.setAttribute("aria-busy", busy ? "true" : "false");
  }
  showElement(refs.loading, busy);
  if (busy) {
    showElement(refs.table, false);
    showElement(refs.records, false);
    showElement(refs.empty, false);
    showElement(refs.pagination, false);
  }
}

function filterValues() {
  const values = { page: state.page, size: MANAGEMENT_PAGE_SIZE };
  if (!refs.filters) {
    return values;
  }

  const status = refs.statusFilter ? refs.statusFilter.value.trim() : "";
  if (status) {
    values.status = status;
  }
  if (!isAdmin) {
    return values;
  }

  const keyword = refs.keywordFilter ? refs.keywordFilter.value.trim() : "";
  const categoryId = refs.categoryFilter ? refs.categoryFilter.value.trim() : "";
  const city = refs.cityFilter ? refs.cityFilter.value.trim() : "";
  const primaryAgentId = refs.agentFilter ? refs.agentFilter.value.trim() : "";

  if (keyword) {
    values.keyword = keyword;
  }
  if (categoryId) {
    values.categoryId = categoryId;
  }
  if (city) {
    values.city = city;
  }
  if (primaryAgentId) {
    values.primaryAgentId = primaryAgentId;
  }
  return values;
}

function actionButton(label, className, action, propertyId) {
  return element("button", {
    className: `btn btn-sm ${className}`.trim(),
    text: label,
    type: "button",
    dataset: { action, propertyId }
  });
}

function propertyCell(row, editHref) {
  const title = row.title || "Untitled property";
  if (state.role !== ROLES.AGENT) {
    const legacyImage = element("img", {
      attributes: {
        src: safeImageUrl(row.primaryImageUrl), alt: "", width: "64", height: "48", loading: "lazy"
      }
    });
    const legacyLink = element("a", { text: title, attributes: { href: editHref } });
    const legacyMeta = element("span", {
      text: `${row.subtype || row.category || "Property"} · ${row.slug || row.id || ""}`
    });
    return element("div", { className: "mgmt-property-cell" }, [
      legacyImage,
      element("div", { className: "mgmt-property-cell__text" }, [legacyLink, legacyMeta])
    ]);
  }
  const image = element("img", {
    attributes: {
      src: safeImageUrl(row.primaryImageUrl),
      alt: "",
      width: "72",
      height: "54",
      loading: "lazy"
    }
  });
  const link = element("a", {
    text: title,
    attributes: { href: editHref, title, "aria-label": title }
  });
  const metadata = [
    labelKey(row.category),
    row.subtype ? labelKey(row.subtype) : "",
    formatArea(row.areaValue, row.areaUnit)
  ]
    .filter((value) => value && value !== "—");
  const meta = element("span", {
    className: "property-table-property__meta",
    text: metadata.join(" · ") || "Property"
  });
  return element("div", { className: "mgmt-property-cell" }, [
    image,
    element("div", { className: "mgmt-property-cell__text" }, [link, meta])
  ]);
}

function actionGroup(row) {
  const id = row.id;
  if (state.role === ROLES.AGENT) {
    return createPropertyTableActions(row, {
      role: state.role,
      onAction: (action, propertyId) => action === "status"
        ? handleStatusAction(propertyId)
        : action === "archive" ? handleArchiveAction(propertyId) : undefined
    });
  }
  const editHref = `/dashboard/${state.role.toLowerCase()}/property-edit.html?id=${encodeURIComponent(id)}`;
  const imagesHref = `/dashboard/${state.role.toLowerCase()}/property-images.html?id=${encodeURIComponent(id)}`;
  const group = element("div", { className: "mgmt-actions" });

  group.append(
    element("a", {
      className: "btn btn-sm btn-outline-primary",
      text: "Edit",
      attributes: { href: editHref }
    }),
    element("a", {
      className: "btn btn-sm btn-outline-secondary",
      text: "Images",
      attributes: { href: imagesHref }
    })
  );

  const targets = permittedTransitions(row, state.role);
  if (targets.length > 0) {
    const label = targets.length === 1 ? transitionLabel(targets[0]) : "Change status";
    group.append(actionButton(label, "btn-outline-dark", "status", id));
  }
  if (isAdmin && row.status !== "ARCHIVED") {
    group.append(actionButton("Archive", "btn-outline-danger", "archive", id));
  }
  return group;
}

function renderTable(rows) {
  if (!refs.tbody) {
    return;
  }
  clear(refs.tbody);

  rows.forEach((row) => {
    const id = row.id;
    const editHref = `/dashboard/${state.role.toLowerCase()}/property-edit.html?id=${encodeURIComponent(id)}`;
    const price = formatPrice(row.price, row.currencyCode);
    const locality = typeof row.locality === "string" ? row.locality.trim() : "";
    const city = typeof row.city === "string" ? row.city.trim() : "";
    const priceContext = listingTypeLabel(row.listingType);

    const tr = element("tr");
    if (state.role !== ROLES.AGENT) {
      const legacyCity = row.locality && row.city ? `${row.locality}, ${row.city}` : row.city || "—";
      tr.append(
        element("td", {}, [propertyCell(row, editHref)]),
        element("td", { className: "mgmt-cell-category" }, [
          element("span", { text: labelKey(row.category) }), element("br"),
          element("small", { className: "text-muted", text: row.subtype ? labelKey(row.subtype) : "" })
        ]),
        element("td", {}, [
          element("span", { text: legacyCity }), element("br"),
          element("small", { className: "text-muted", text: formatArea(row.areaValue, row.areaUnit) })
        ]),
        element("td", { text: price, className: "mgmt-cell-number" }),
        element("td", {}, [statusBadge(row.status)]),
        element("td", {}, [actionGroup(row)])
      );
      refs.tbody.append(tr);
      return;
    }
    tr.append(
      element("td", {}, [propertyCell(row, editHref)]),
      element("td", {}, [
        element("span", { className: "property-table-location__locality", text: locality || city || "Location not set" }),
        city && locality ? element("small", { className: "property-table-location__city", text: city }) : null
      ]),
      element("td", { className: "mgmt-cell-number property-table-price" }, [
        element("span", { text: price, attributes: { title: price, "aria-label": `${price}${priceContext !== "—" ? `, ${priceContext}` : ""}` } }),
        priceContext !== "—" ? element("small", { className: "property-table-price__context", text: priceContext }) : null
      ]),
      element("td", {}, [statusBadge(row.status)]),
      element("td", {}, [actionGroup(row)])
    );
    refs.tbody.append(tr);
  });
}

function renderRecords(rows) {
  if (!refs.records) {
    return;
  }
  clear(refs.records);

  rows.forEach((row) => {
    const editHref = `/dashboard/${state.role.toLowerCase()}/property-edit.html?id=${encodeURIComponent(row.id)}`;
    const image = element("img", {
      attributes: {
        src: safeImageUrl(row.primaryImageUrl),
        alt: "",
        width: "64",
        height: "64",
        loading: "lazy"
      }
    });
    const title = element("h3", { className: "mgmt-record__title" }, [
      element("a", {
        text: row.title || "Untitled property",
        attributes: {
          href: editHref,
          ...(state.role === ROLES.AGENT
            ? { title: row.title || "Untitled property", "aria-label": row.title || "Untitled property" }
            : {})
        }
      }),
      statusBadge(row.status)
    ]);
    const mobileMetadata = state.role === ROLES.AGENT
      ? [
          labelKey(row.category),
          row.subtype ? labelKey(row.subtype) : "",
          formatArea(row.areaValue, row.areaUnit)
        ].filter((value) => value && value !== "—").join(" · ")
      : "";
    const mobileLocation = [row.locality, row.city].filter((value) => typeof value === "string" && value.trim()).join(", ") || "Location not set";
    const mobilePrice = formatPrice(row.price, row.currencyCode);
    const mobilePurpose = listingTypeLabel(row.listingType);
    const meta = element("p", {
      className: "mgmt-record__meta",
      text: state.role === ROLES.AGENT
        ? `${mobileMetadata || "Property"} · ${mobileLocation} · ${mobilePrice}${mobilePurpose !== "—" ? ` · ${mobilePurpose}` : ""}`
        : `${row.category || "Property"} · ${row.locality || row.city || "Location not set"} · ${mobilePrice}`
    });
    const record = element("div", { className: "mgmt-record" }, [
      image,
      element("div", { className: "mgmt-record__body" }, [title, meta, actionGroup(row)])
    ]);
    refs.records.append(record);
  });
}

function renderPagination(meta) {
  if (!refs.pagination) {
    return;
  }
  const total = Number(meta?.totalElements ?? 0);
  const page = Number(meta?.page ?? state.page);
  const size = Number(meta?.size ?? MANAGEMENT_PAGE_SIZE);
  const hasPrevious = Boolean(meta?.hasPrevious);
  const hasNext = Boolean(meta?.hasNext);

  const start = total === 0 ? 0 : page * size + 1;
  const end = Math.min(total, (page + 1) * size);
  if (refs.paginationSummary) {
    refs.paginationSummary.textContent = `Showing ${start}–${end} of ${total}`;
  }
  if (refs.prev) {
    refs.prev.disabled = !hasPrevious;
  }
  if (refs.next) {
    refs.next.disabled = !hasNext;
  }
  showElement(refs.pagination, total > 0);
}

function renderList(payload) {
  const rows = Array.isArray(payload?.data) ? payload.data : [];
  const meta = payload?.meta || null;
  state.rows = rows;
  state.meta = meta;

  const total = Number(meta?.totalElements ?? rows.length);
  if (refs.summary) {
    refs.summary.textContent = `${total} ${total === 1 ? "property" : "properties"}`;
  }

  renderTable(rows);
  renderRecords(rows);
  renderPagination(meta);

  showElement(refs.table, rows.length > 0);
  showElement(refs.records, rows.length > 0);
  showElement(refs.empty, rows.length === 0);
}

let listSequence = 0;

async function loadList() {
  const sequence = ++listSequence;
  setBusy(true);
  clearListError();
  try {
    const params = filterValues();
    const payload = isAdmin
      ? await listAdminProperties(params)
      : await listAgentProperties(params);
    if (sequence !== listSequence) return;
    if (state.page > 0 && !payload.data.length && payload.meta?.totalPages <= state.page) {
      state.page = Math.max(0, payload.meta.totalPages - 1);
      return loadList();
    }
    renderList(payload);
  } catch (error) {
    if (sequence !== listSequence) return;
    if (handleApiError(error, { onForbidden: showAccessDenied })) {
      return;
    }
    showListError(messageForError(error, "load"));
  } finally {
    if (sequence === listSequence) setBusy(false);
  }
}

function openStatusDialog(property, targets) {
  return new Promise((resolve) => {
    const previousFocus = document.activeElement;
    const dialog = element("dialog", {
      className: "ev-modal",
      attributes: {
        "aria-labelledby": "propertyStatusDialogTitle",
        "aria-describedby": "propertyStatusDialogMessage"
      }
    });

    const heading = element("h2", {
      id: "propertyStatusDialogTitle",
      className: "ev-modal__title",
      text: "Change property status"
    });
    const message = element("p", {
      id: "propertyStatusDialogMessage",
      className: "ev-modal__body",
      text: `${property.title || "This property"} is currently ${statusLabel(property.status)}.`
    });

    const select = element("select", {
      className: "form-select",
      id: "propertyStatusTarget",
      attributes: { "aria-label": "Target status" }
    });
    targets.forEach((target) => {
      select.append(
        element("option", {
          value: target,
          text: `${transitionLabel(target)} (${statusLabel(target)})`
        })
      );
    });

    const warning = element("p", {
      className: "ev-modal__warning",
      hidden: true
    });

    const updateWarning = () => {
      const target = select.value;
      const consequential = isConsequentialTransition(property.status, target);
      warning.hidden = !consequential;
      warning.textContent = consequential
        ? "This changes the listing's availability and may affect customers. Continue only when the transaction or decision is final."
        : "";
    };
    select.addEventListener("change", updateWarning);

    const cancel = element("button", {
      className: "btn btn-secondary",
      text: "Cancel",
      type: "button"
    });
    const accept = element("button", {
      className: "btn btn-primary",
      text: "Confirm status change",
      type: "button"
    });
    const form = element("form", { attributes: { method: "dialog" } }, [
      heading,
      message,
      element("div", { className: "mgmt-field" }, [
        element("label", { attributes: { for: "propertyStatusTarget" }, text: "New status" }),
        select
      ]),
      warning,
      element("div", { className: "ev-modal__actions" }, [cancel, accept])
    ]);
    dialog.append(form);
    document.body.append(dialog);

    let settled = false;
    const finish = (value) => {
      if (settled) {
        return;
      }
      settled = true;
      resolve(value);
      if (dialog.open && typeof dialog.close === "function") {
        dialog.close();
      }
      dialog.remove();
      if (previousFocus && typeof previousFocus.focus === "function") {
        previousFocus.focus();
      }
    };

    cancel.addEventListener("click", () => finish(null));
    accept.addEventListener("click", () => finish(select.value));
    dialog.addEventListener("cancel", (event) => {
      event.preventDefault();
      finish(null);
    });
    updateWarning();
    if (typeof dialog.showModal === "function") {
      dialog.showModal();
    } else {
      dialog.setAttribute("open", "");
    }
    select.focus();
  });
}

async function handleStatusAction(propertyId) {
  try {
    const detail = await getProperty(propertyId);
    const property = detail.data || state.rows.find((row) => row.id === propertyId);
    if (!property) {
      toast("This property is no longer available.", "error");
      return;
    }

    const targets = permittedTransitions(property, state.role);
    if (targets.length === 0) {
      toast("No further status changes are available for this listing.", "error");
      return;
    }

    const target = await openStatusDialog(property, targets);
    if (!target) {
      return;
    }

    await changePropertyStatus(property.id, target);
    toast(`${statusLabel(target)} status saved.`);
    await loadList();
  } catch (error) {
    if (handleApiError(error, { onForbidden: showAccessDenied })) {
      return;
    }
    toast(messageForError(error), "error");
  }
}

async function handleArchiveAction(propertyId) {
  const row = state.rows.find((item) => item.id === propertyId);
  const label = row?.title || "this property";
  const confirmed = await confirmDialog({
    title: "Archive property",
    message: `Archive ${label}? Archived listings are terminal and cannot be reopened from this page.`,
    confirmLabel: "Archive property",
    destructive: true
  });
  if (!confirmed) {
    return;
  }

  try {
    await archiveProperty(propertyId);
    toast("Property archived.");
    await loadList();
  } catch (error) {
    if (handleApiError(error, { onForbidden: showAccessDenied })) {
      return;
    }
    toast(messageForError(error), "error");
  }
}

function wireEvents() {
  if (refs.filters) {
    refs.filters.addEventListener("submit", (event) => {
      event.preventDefault();
      state.page = 0;
      loadList();
    });
  }
  if (refs.reset) {
    refs.reset.addEventListener("click", () => {
      if (refs.filters) {
        refs.filters.reset();
      }
      state.page = 0;
      loadList();
    });
  }
  if (refs.prev) {
    refs.prev.addEventListener("click", () => {
      if (state.page > 0) {
        state.page -= 1;
        loadList();
      }
    });
  }
  if (refs.next) {
    refs.next.addEventListener("click", () => {
      if (state.meta?.hasNext) {
        state.page += 1;
        loadList();
      }
    });
  }
  if (refs.content) {
    refs.content.addEventListener("click", (event) => {
      const button = event.target?.closest?.("[data-action][data-property-id]");
      if (!button) {
        return;
      }
      const { action, propertyId } = button.dataset;
      const handler = action === "status" ? handleStatusAction : action === "archive" ? handleArchiveAction : null;
      if (!handler || button.disabled) return;

      const restoreFocus = document.activeElement === button;
      button.disabled = true;
      void handler(propertyId).finally(() => {
        button.disabled = false;
        if (restoreFocus && document.activeElement === document.body) {
          const destination = button.isConnected ? button : refs.filters?.querySelector("input, select");
          destination?.focus();
        }
      });
    });
  }
}

function populateStatusFilter() {
  if (!refs.statusFilter) {
    return;
  }
  STATUS_FILTERS.forEach((status) => {
    refs.statusFilter.append(
      element("option", { value: status, text: `${statusLabel(status)} (${status})` })
    );
  });
  const initial = new URLSearchParams(window.location.search).get("status");
  if (STATUS_FILTERS.includes(initial)) {
    refs.statusFilter.value = initial;
  }
}

async function populateCategoryFilter() {
  if (!refs.categoryFilter) {
    return;
  }
  try {
    const payload = await getCategories();
    const categories = Array.isArray(payload?.data) ? payload.data : [];
    categories.forEach((category) => {
      refs.categoryFilter.append(
        element("option", { value: category.id, text: category.name || "Category" })
      );
    });
  } catch {
    refs.categoryFilter.disabled = true;
    refs.categoryFilter.title = "Categories are temporarily unavailable.";
  }
}

async function start() {
  const user = await requireManagementRole([ROLES.ADMIN, ROLES.AGENT]);
  if (!user) {
    return;
  }
  state.role = user.role === ROLES.AGENT ? ROLES.AGENT : ROLES.ADMIN;
  if (state.role !== declaredRole) {
    showAccessDenied();
    return;
  }

  initManagementShell({
    role: state.role,
    active: "properties"
  });
  populateStatusFilter();
  wireEvents();

  if (isAdmin) {
    await populateCategoryFilter();
  }
  await loadList();
}

start();
