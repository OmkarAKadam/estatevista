/** Intersect the message with both its scroll container and the browser viewport. */
export function intersectsReadViewport(message, scroll, width, height) {
  const visibleWidth = Math.min(message.right, scroll.right, width) - Math.max(message.left, scroll.left, 0);
  const visibleHeight = Math.min(message.bottom, scroll.bottom, height) - Math.max(message.top, scroll.top, 0);
  return visibleWidth > 0 && visibleHeight >= Math.min(12, message.bottom - message.top) &&
    message.bottom > message.top;
}
