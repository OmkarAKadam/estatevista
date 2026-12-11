import { errorMessage } from "../dashboard/ui.js";

export const categories = [
  ["MISLEADING_INFORMATION", "Misleading information"], ["FRAUDULENT_LISTING", "Fraudulent listing"],
  ["INAPPROPRIATE_IMAGES", "Inappropriate images"], ["DUPLICATE_LISTING", "Duplicate listing"],
  ["NO_LONGER_AVAILABLE", "Property no longer available"], ["INCORRECT_LOCATION", "Incorrect location"],
  ["OTHER", "Other"]
];

export const uuid = /^[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}$/i;

const ist = new Intl.DateTimeFormat("en-IN", {
  dateStyle: "medium", timeStyle: "short", timeZone: "Asia/Kolkata"
});

export function formatIst(value) {
  const date = value ? new Date(value) : null;
  return date && Number.isFinite(date.valueOf()) ? ist.format(date) + " IST" : "";
}

export function workflowError(error) {
  if ([400, 409, 429].includes(error?.status) && error.code && typeof error.message === "string") {
    return error.message;
  }
  return errorMessage(error);
}
