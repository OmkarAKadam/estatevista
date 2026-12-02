import { createChatConnection } from "./chat-connection.js";
import { registerChatTeardown } from "./chat-lifecycle.js";

let active = null;
let script = null;

function loadStomp() {
  if (window.StompJs?.Client) return Promise.resolve();
  if (!script) {
    script = new Promise((resolve, reject) => {
      const tag = document.createElement("script");
      tag.src = "/vendor/stompjs/7.5.0/stomp.umd.js";
      tag.onload = resolve;
      tag.onerror = () => {
        tag.remove();
        script = null;
        reject(new Error("Live updates unavailable"));
      };
      document.head.append(tag);
    });
  }
  return script;
}

function stop(hub) {
  if (active !== hub) return;
  active = null;
  hub.dispose();
  hub.listeners.clear();
  hub.connection.destroy();
}

export function joinChatConnection(listeners) {
  if (!active) {
    const hub = { listeners: new Set() };
    function emit(key, value) {
      for (const listener of [...hub.listeners]) listener[key]?.(value);
    }
    hub.connection = createChatConnection({
      onEvent: (event) => emit("onEvent", event),
      onStatus: (status) => emit("onStatus", status),
      onReconnect: () => emit("onReconnect")
    });
    hub.dispose = registerChatTeardown(() => stop(hub));
    active = hub;
    loadStomp().then(() => {
      if (active === hub) hub.connection.start();
    }).catch(() => {
      if (active === hub) emit("onStatus", "disconnected");
    });
  }
  const hub = active;
  hub.listeners.add(listeners);
  listeners.onStatus?.(hub.connection.getState());
  return {
    isConnected: hub.connection.isConnected,
    send: hub.connection.send,
    retry() {
      loadStomp().then(() => {
        if (active === hub) hub.connection.retry();
      }).catch(() => listeners.onStatus?.("disconnected"));
    },
    destroy() {
      hub.listeners.delete(listeners);
      if (!hub.listeners.size) stop(hub);
    }
  };
}
