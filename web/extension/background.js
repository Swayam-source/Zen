const CLIENTS = [
  { clientName: "ANDROID_VR", clientVersion: "1.60.19", androidSdkVersion: 32 },
  { clientName: "IOS", clientVersion: "19.45.4" },
  { clientName: "WEB_REMIX", clientVersion: "1.20261101.01.00" }
];

chrome.runtime.onInstalled.addListener(async () => {
  await chrome.declarativeNetRequest.updateDynamicRules({
    removeRuleIds: [1, 2],
    addRules: [
      {
        id: 1, priority: 1,
        action: { type: "modifyHeaders", requestHeaders: [
          { header: "Origin", operation: "set", value: "https://music.youtube.com" },
          { header: "Referer", operation: "set", value: "https://music.youtube.com/" }
        ]},
        condition: { urlFilter: "||music.youtube.com/youtubei/", resourceTypes: ["xmlhttprequest"] }
      },
      {
        id: 2, priority: 1,
        action: {
          type: "modifyHeaders",
          requestHeaders: [
            { header: "Origin", operation: "set", value: "https://music.youtube.com" },
            { header: "Referer", operation: "set", value: "https://music.youtube.com/" }
          ],
          responseHeaders: [{ header: "Access-Control-Allow-Origin", operation: "set", value: "*" }]
        },
        condition: { urlFilter: "||googlevideo.com/", resourceTypes: ["xmlhttprequest", "media"] }
      }
    ]
  });
});

async function buildAuth() {
  for (const url of ["https://music.youtube.com", "https://www.youtube.com"]) {
    for (const name of ["__Secure-3PAPISID", "SAPISID", "__Secure-1PAPISID"]) {
      const c = await chrome.cookies.get({ url, name }).catch(() => null);
      if (c && c.value) {
        const ts = Math.floor(Date.now() / 1000);
        const buf = await crypto.subtle.digest("SHA-1", new TextEncoder().encode(ts + " " + c.value + " https://music.youtube.com"));
        const hex = Array.from(new Uint8Array(buf)).map((b) => b.toString(16).padStart(2, "0")).join("");
        return "SAPISIDHASH " + ts + "_" + hex;
      }
    }
  }
  return null;
}

async function ytmPost(endpoint, body, client = CLIENTS[2]) {
  const auth = await buildAuth();
  const headers = { "Content-Type": "application/json", "X-Origin": "https://music.youtube.com", "X-Goog-AuthUser": "0" };
  if (auth) headers["Authorization"] = auth;
  const res = await fetch("https://music.youtube.com/youtubei/v1/" + endpoint + "?prettyPrint=false", {
    method: "POST", credentials: "include", headers,
    body: JSON.stringify({ context: { client }, ...body })
  });
  if (!res.ok) throw new Error("HTTP " + res.status);
  return { data: await res.json(), signedIn: Boolean(auth) };
}

function extractTracks(node, out = []) {
  if (!node || typeof node !== "object") return out;
  if (node.musicResponsiveListItemRenderer) {
    const r = node.musicResponsiveListItemRenderer;
    const videoId = (r.playlistItemData && r.playlistItemData.videoId) || (r.overlay && r.overlay.musicItemThumbnailOverlayRenderer && r.overlay.musicItemThumbnailOverlayRenderer.content && r.overlay.musicItemThumbnailOverlayRenderer.content.musicPlayButtonRenderer && r.overlay.musicItemThumbnailOverlayRenderer.content.musicPlayButtonRenderer.playNavigationEndpoint && r.overlay.musicItemThumbnailOverlayRenderer.content.musicPlayButtonRenderer.playNavigationEndpoint.watchEndpoint && r.overlay.musicItemThumbnailOverlayRenderer.content.musicPlayButtonRenderer.playNavigationEndpoint.watchEndpoint.videoId);
    const cols = r.flexColumns || [];
    const title = cols[0] && cols[0].musicResponsiveListItemFlexColumnRenderer && cols[0].musicResponsiveListItemFlexColumnRenderer.text && cols[0].musicResponsiveListItemFlexColumnRenderer.text.runs && cols[0].musicResponsiveListItemFlexColumnRenderer.text.runs.map((x) => x.text).join("");
    const artist = (cols[1] && cols[1].musicResponsiveListItemFlexColumnRenderer && cols[1].musicResponsiveListItemFlexColumnRenderer.text && cols[1].musicResponsiveListItemFlexColumnRenderer.text.runs && cols[1].musicResponsiveListItemFlexColumnRenderer.text.runs.map((x) => x.text).join("")) || "Unknown";
    const thumbs = (r.thumbnail && r.thumbnail.musicThumbnailRenderer && r.thumbnail.musicThumbnailRenderer.thumbnail && r.thumbnail.musicThumbnailRenderer.thumbnail.thumbnails) || [];
    const rawArt = thumbs.length ? thumbs[thumbs.length - 1].url : "";
    const artwork = rawArt ? rawArt.replace(/=w[0-9]+-h[0-9]+/, "=w544-h544") : "";
    if (videoId && title) out.push({ videoId, title, artist, artwork });
  }
  for (const v of Object.values(node)) {
    if (Array.isArray(v)) v.forEach((x) => extractTracks(x, out));
    else if (v && typeof v === "object") extractTracks(v, out);
  }
  return out;
}

function extractPlaylists(node, out = []) {
  if (!node || typeof node !== "object") return out;
  const twoRow = node.musicTwoRowItemRenderer;
  if (twoRow) {
    const rawId = (twoRow.navigationEndpoint && twoRow.navigationEndpoint.browseEndpoint && twoRow.navigationEndpoint.browseEndpoint.browseId) || (twoRow.thumbnailOverlay && twoRow.thumbnailOverlay.musicItemThumbnailOverlayRenderer && twoRow.thumbnailOverlay.musicItemThumbnailOverlayRenderer.content && twoRow.thumbnailOverlay.musicItemThumbnailOverlayRenderer.content.musicPlayButtonRenderer && twoRow.thumbnailOverlay.musicItemThumbnailOverlayRenderer.content.musicPlayButtonRenderer.playNavigationEndpoint && twoRow.thumbnailOverlay.musicItemThumbnailOverlayRenderer.content.musicPlayButtonRenderer.playNavigationEndpoint.watchPlaylistEndpoint && twoRow.thumbnailOverlay.musicItemThumbnailOverlayRenderer.content.musicPlayButtonRenderer.playNavigationEndpoint.watchPlaylistEndpoint.playlistId);
    const title = twoRow.title && twoRow.title.runs && twoRow.title.runs.map((x) => x.text).join("");
    const subtitle = (twoRow.subtitle && twoRow.subtitle.runs && twoRow.subtitle.runs.map((x) => x.text).join("")) || "YouTube Music";
    const thumbs = (twoRow.thumbnailRenderer && twoRow.thumbnailRenderer.musicThumbnailRenderer && twoRow.thumbnailRenderer.musicThumbnailRenderer.thumbnail && twoRow.thumbnailRenderer.musicThumbnailRenderer.thumbnail.thumbnails) || [];
    const rawArt = thumbs.length ? thumbs[thumbs.length - 1].url : "";
    const artwork = rawArt ? rawArt.replace(/=w[0-9]+-h[0-9]+/, "=w544-h544") : "";
    if (rawId && title && rawId !== "FEmusic_liked_videos" && !rawId.startsWith("UC")) {
      const browseId = rawId.startsWith("VL") ? rawId : "VL" + rawId;
      out.push({ browseId, title, subtitle, artwork });
    }
  }
  for (const v of Object.values(node)) {
    if (Array.isArray(v)) v.forEach((x) => extractPlaylists(x, out));
    else if (v && typeof v === "object") extractPlaylists(v, out);
  }
  return out;
}

chrome.runtime.onMessage.addListener((msg, _s, sendResponse) => {
  (async () => {
    if (msg.type === "SEARCH_YTM") {
      const { data } = await ytmPost("search", { query: msg.payload.query, params: "EgWKAQIIAWoKEAMQBBAJEAoQBQ%3D%3D" });
      return { tracks: extractTracks(data).slice(0, 25) };
    }
    if (msg.type === "GET_LIBRARY") {
      const [a, b] = await Promise.all([
        ytmPost("browse", { browseId: "FEmusic_liked_playlists" }).catch(() => ({ data: {}, signedIn: false })),
        ytmPost("browse", { browseId: "FEmusic_library_landing" }).catch(() => ({ data: {}, signedIn: false }))
      ]);
      const seen = new Set();
      const playlists = [...extractPlaylists(a.data), ...extractPlaylists(b.data)].filter((p) => {
        if (seen.has(p.browseId)) return false;
        seen.add(p.browseId);
        return true;
      });
      return { signedIn: a.signedIn || b.signedIn, playlists };
    }
    if (msg.type === "GET_PLAYLIST") {
      let id = msg.payload.browseId || "";
      if (id.startsWith("PL") || id.startsWith("OLAK") || id.startsWith("RD")) id = "VL" + id;
      const { data } = await ytmPost("browse", { browseId: id });
      return { tracks: extractTracks(data) };
    }
    if (msg.type === "GET_SPOTIFY_LIBRARY") {
      const r = await fetch("https://open.spotify.com/get_access_token?reason=transport&productType=web_player", { credentials: "include" });
      const tok = await r.json();
      if (tok.isAnonymous || !tok.accessToken) return { signedIn: false, playlists: [] };
      const res = await fetch("https://api.spotify.com/v1/me/playlists?limit=30", { headers: { Authorization: "Bearer " + tok.accessToken } });
      const json = await res.json();
      return {
        signedIn: true,
        playlists: (json.items || []).filter(Boolean).map((p) => ({
          spotifyId: p.id, title: p.name, subtitle: ((p.tracks && p.tracks.total) || 0) + " songs · Spotify", artwork: (p.images && p.images[0] && p.images[0].url) || ""
        }))
      };
    }
    if (msg.type === "GET_SPOTIFY_PLAYLIST") {
      const r = await fetch("https://open.spotify.com/get_access_token?reason=transport&productType=web_player", { credentials: "include" });
      const tok = await r.json();
      const res = await fetch("https://api.spotify.com/v1/playlists/" + msg.payload.spotifyId + "/tracks?limit=30", { headers: { Authorization: "Bearer " + tok.accessToken } });
      const json = await res.json();
      const tracks = [];
      for (const item of (json.items || []).map((i) => i.track).filter((t) => t && t.name)) {
        const artist = (item.artists || []).map((a) => a.name).join(", ");
        const { data } = await ytmPost("search", { query: item.name + " " + artist, params: "EgWKAQIIAWoKEAMQBBAJEAoQBQ%3D%3D" });
        const m = extractTracks(data)[0];
        if (m) tracks.push({ ...m, artwork: (item.album && item.album.images && item.album.images[0] && item.album.images[0].url) || m.artwork });
      }
      return { tracks };
    }
    if (msg.type === "RESOLVE_STREAM") {
      for (const client of CLIENTS) {
        try {
          const { data } = await ytmPost("player", { videoId: msg.payload.videoId }, client);
          const formats = ((data.streamingData && data.streamingData.adaptiveFormats) || [])
            .filter((f) => f.mimeType && f.mimeType.startsWith("audio/") && f.url)
            .sort((a, b) => (b.bitrate || 0) - (a.bitrate || 0));
          if (!formats.length) continue;
          const chosen = (msg.payload && msg.payload.quality === "standard")
            ? (formats.find((f) => (f.bitrate || 0) <= 140000) || formats[formats.length - 1])
            : formats[0];
          const part = (chosen.mimeType || "").split("codecs=")[1] || "";
          const codec = part.replace(/"/g, "") || "opus";
          return { streamUrl: chosen.url, bitrate: chosen.bitrate || 128000, codec, sampleRate: chosen.audioSampleRate || "48000" };
        } catch (_) {}
      }
      throw new Error("No direct audio stream available");
    }
  })().then((payload) => sendResponse({ payload })).catch((err) => sendResponse({ error: err.message }));
  return true;
});
