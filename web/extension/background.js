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

async function buildSapisidAuth() {
  try {
    const cookie =
      (await chrome.cookies.get({ url: "https://music.youtube.com", name: "__Secure-3PAPISID" })) ||
      (await chrome.cookies.get({ url: "https://music.youtube.com", name: "SAPISID" }));
    if (!cookie?.value) return null;
    const ts = Math.floor(Date.now() / 1000);
    const data = new TextEncoder().encode(`${ts} ${cookie.value} https://music.youtube.com`);
    const digest = await crypto.subtle.digest("SHA-1", data);
    const hex = Array.from(new Uint8Array(digest)).map((b) => b.toString(16).padStart(2, "0")).join("");
    return `SAPISIDHASH ${ts}_${hex}`;
  } catch (_) {
    return null;
  }
}

async function ytmPost(endpoint, body) {
  const auth = await buildSapisidAuth();
  const headers = {
    "Content-Type": "application/json",
    "X-Origin": "https://music.youtube.com"
  };
  if (auth) headers["Authorization"] = auth;
  const res = await fetch(`https://music.youtube.com/youtubei/v1/${endpoint}?prettyPrint=false`, {
    method: "POST",
    credentials: "include",
    headers,
    body: JSON.stringify({ context: YTM_CONTEXT, ...body })
  });
  if (!res.ok) throw new Error(`YouTube Music HTTP ${res.status}`);
  return { data: await res.json(), signedIn: Boolean(auth) };
}

function extractTracks(node, out = []) {
  if (!node || typeof node !== "object") return out;
  if (node.musicResponsiveListItemRenderer) {
    const r = node.musicResponsiveListItemRenderer;
    const videoId =
      r.playlistItemData?.videoId ||
      r.overlay?.musicItemThumbnailOverlayRenderer?.content?.musicPlayButtonRenderer?.playNavigationEndpoint?.watchEndpoint?.videoId;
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

function extractPlaylists(node, out = []) {
  if (!node || typeof node !== "object") return out;
  if (node.musicTwoRowItemRenderer) {
    const r = node.musicTwoRowItemRenderer;
    const browseId = r.navigationEndpoint?.browseEndpoint?.browseId;
    const title = r.title?.runs?.[0]?.text;
    const subtitle = r.subtitle?.runs?.map((x) => x.text).join("") || "Playlist";
    const thumbs = r.thumbnailRenderer?.musicThumbnailRenderer?.thumbnail?.thumbnails || [];
    const artwork = thumbs[thumbs.length - 1]?.url?.replace(/=w\d+-h\d+/, "=w544-h544") || "";
    if (browseId && title && (browseId.startsWith("VL") || browseId.startsWith("PL") || browseId === "FEmusic_liked_videos")) {
      out.push({ browseId, title, subtitle, artwork });
    }
  }
  for (const v of Object.values(node)) {
    if (Array.isArray(v)) v.forEach((item) => extractPlaylists(item, out));
    else if (v && typeof v === "object") extractPlaylists(v, out);
  }
  return out;
}

chrome.runtime.onMessage.addListener((msg, _sender, sendResponse) => {
  (async () => {
    if (msg.type === "SEARCH_YTM") {
      const { data } = await ytmPost("search", { query: msg.payload.query, params: "EgWKAQIIAWoKEAMQBBAJEAoQBQ%3D%3D" });
      return { tracks: extractTracks(data).slice(0, 25) };
    }
    if (msg.type === "GET_LIBRARY") {
      const { data, signedIn } = await ytmPost("browse", { browseId: "FEmusic_library_landing" });
      const seen = new Set();
      const playlists = extractPlaylists(data).filter((p) => {
        if (seen.has(p.browseId)) return false;
        seen.add(p.browseId);
        return true;
      });
      return { signedIn, playlists };
    }
    if (msg.type === "GET_PLAYLIST") {
      let browseId = msg.payload.browseId || "";
      if (browseId.startsWith("PL") || browseId.startsWith("OLAK")) browseId = "VL" + browseId;
      const { data } = await ytmPost("browse", { browseId });
      return { tracks: extractTracks(data) };
    }
    if (msg.type === "RESOLVE_STREAM") {
      const { data } = await ytmPost("player", { videoId: msg.payload.videoId });
      const formats = (data.streamingData?.adaptiveFormats || [])
        .filter((f) => f.mimeType?.startsWith("audio/") && f.url)
        .sort((a, b) => (b.bitrate || 0) - (a.bitrate || 0));
      if (!formats.length) throw new Error("No direct audio stream returned");
      const pref = msg.payload?.quality || "high";
      const chosen = pref === "standard"
        ? (formats.find((f) => (f.bitrate || 0) <= 140000) || formats[formats.length - 1])
        : formats[0];
      const codecMatch = (chosen.mimeType || "").match(/codecs="([^"]+)"/);
      return {
        streamUrl: chosen.url,
        bitrate: chosen.bitrate || 128000,
        codec: codecMatch ? codecMatch[1] : "opus",
        sampleRate: chosen.audioSampleRate || "48000"
      };
    }
    throw new Error("Unknown message type");
  })()
    .then((payload) => sendResponse({ payload }))
    .catch((err) => sendResponse({ error: err.message }));
  return true;
});
