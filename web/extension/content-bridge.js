window.postMessage({ source: "zen-extension", type: "ZEN_EXT_READY" }, "*");

window.addEventListener("message", (event) => {
  if (event.source !== window || !event.data || event.data.source !== "zen-web") return;
  if (event.data.type === "ZEN_PING") {
    window.postMessage({ source: "zen-extension", type: "ZEN_EXT_READY" }, "*");
    return;
  }
  chrome.runtime.sendMessage(event.data, (response) => {
    const err = chrome.runtime.lastError?.message || response?.error;
    window.postMessage({
      source: "zen-extension",
      id: event.data.id,
      payload: response?.payload,
      error: err || null
    }, "*");
  });
});
