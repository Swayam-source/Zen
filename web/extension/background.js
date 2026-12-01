const YTM_CONTEXT = {
  client: { clientName: "WEB_REMIX", clientVersion: "1.20261101.01.00" }
};

chrome.runtime.onInstalled.addListener(async () => {
  await chrome.declarativeNetRequest.updateDynamicRules({
    removeRuleIds: [1, 2],
    addRules: [
      {
        id: 1,
        priority: 1,
        action: {
          type: "modifyHeaders",
          requestHeaders: [
            { header: "Origin", operation: "set", value: "https://music.youtube.com" },
            { header: "Referer", operation: "set", value: "https://music.youtube.com/" }
          ]
        },
        condition: {
          urlFilter: "||music.youtube.com/youtubei/",
          resourceTypes: ["xmlhttprequest"]
        }
      },
      {
        id: 2,
        priority: 1,
        action: {
          type: "modifyHeaders",
          requestHeaders: [
            { header: "Origin", operation: "set", value: "https://music.youtube.com" },
            { header: "Referer", operation: "set", value: "https://music.youtube.com/" }
          ],
          responseHeaders: [
            { header: "Access-Control-Allow-Origin", operation: "set", value: "*" }
          ]
        },
        condition: {
          urlFilter: "||googlevideo.com/",
          resourceTypes: ["xmlhttprequest", "media"]
        }
      }
    ]
  });
});

async function ytmPost(endpoint, body) {
  const res = await fetch(`https://music.youtube.com/youtubei/v1/${endpoint}?prettyPrint=false`, {
    method: "POST",
    credentials: "include",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ context: YTM_CONTEXT, ...body })
  });
  if (!res.ok) throw new Error(`YouTube Music HTTP ${res.status}`);
  return res.json();
}

function extractTracks(node, out = []) {
  if (!node || typeof node !== "object") return out;
  if (node.musicResponsiveListItemRenderer) {
    const r = node.musicResponsiveListItemRenderer;
    const videoId = r.playlistItemData?.videoId || r.overlay?.musicItemThumbnailOverlayRenderer?.content?.musicPlayButtonRenderer?.playNavigationEndpoint?.watchEndpoint?.videoId;
    const cols = r.flexColumns || [];
    const title = cols[0]?.musicResponsiveListItemFlexColumnRenderer?.text?.runs?.[0]?.text;
    const artist = cols[1]?.musicResponsiveListItemFlexColumnRenderer?.text?.runs?.map((x) => x.text).join("") || "Unknown";
    const thumbs = r.thumbnail?.musicThumbnailRenderer?.thumbnail?.thumbnails || [];
    const artwork = thumbs[thumbs.length - 1]?.url?.replace(/=w\d+-h\d+/, "=w544-h544") || "";
    if (videoId && title) out.push({ videoId, title, artist, artwork });
  }
  for (const v of Object.values(node)) {
    if (Array.isArray(v)) v.forEach((item) => extractTracks(item, out));
    else if (v && typeof v === "object") extractTracks(v, out);
  }
  return out;
}

chrome.runtime.onMessage.addListener((msg, _sender, sendResponse) => {
  (async () => {
    if (msg.type === "SEARCH_YTM") {
      const data = await ytmPost("search", { query: msg.payload.query, params: "EgWKAQIIAWoKEAMQBBAJEAoQBQ%3D%3D" });
      return { tracks: extractTracks(data).slice(0, 25) };
    }
    if (msg.type === "RESOLVE_STREAM") {
      const data = await ytmPost("player", { videoId: msg.payload.videoId });
      const formats = (data.streamingData?.adaptiveFormats || [])
        .filter((f) => f.mimeType?.startsWith("audio/") && f.url)
        .sort((a, b) => (b.bitrate || 0) - (a.bitrate || 0));
      const pref = msg.payload?.quality || "high";
      const chosen = pref === "standard"
        ? (formats.find((f) => (f.bitrate || 0) <= 140000) || formats[formats.length - 1])
        : formats[0];
      if (!formats.length) throw new Error("No direct audio stream returned");
      return { streamUrl: chosen.url, bitrate: chosen.bitrate };
    }
    throw new Error("Unknown message type");
  })()
    .then((payload) => sendResponse({ payload }))
    .catch((err) => sendResponse({ error: err.message }));
  return true;
});
