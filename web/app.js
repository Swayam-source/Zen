(() => {
  const $ = (id) => document.getElementById(id);
  const audio = $("audioEl");

  const PLAY_SVG = '<polygon points="6 3 20 12 6 21 6 3"/>';
  const PAUSE_SVG = '<rect x="6" y="4" width="4" height="16" rx="1"/><rect x="14" y="4" width="4" height="16" rx="1"/>';

  const DISCOVERY_POOL = [
    "Cigarettes After Sex",
    "Radiohead",
    "Djo End of Beginning",
    "Mac DeMarco",
    "The Strokes",
    "Beach House",
    "TV Girl",
    "Nirvana",
    "Pixies",
    "Mr.Kitty After Dark",
    "Tame Impala",
    "Arctic Monkeys"
  ];

  const savedPrefs = JSON.parse(localStorage.getItem("zen_web_settings") || "{}");
  const settings = {
    quality: savedPrefs.quality || "high",
    reducedBlur: Boolean(savedPrefs.reducedBlur),
    ambientMesh: savedPrefs.ambientMesh !== false,
    autoplay: savedPrefs.autoplay !== false,
    crossfade: Number(savedPrefs.crossfade || 0),
    nerdStats: Boolean(savedPrefs.nerdStats),
    shareHistory: savedPrefs.shareHistory !== false,
    rpcEnabled: Boolean(savedPrefs.rpcEnabled),
    rpcType: savedPrefs.rpcType || "Listening to",
    rpcAppId: savedPrefs.rpcAppId || "1575110541645455441"
  };

  let likedTracks = JSON.parse(localStorage.getItem("zen_liked_tracks") || "[]");
  let customPlaylists = JSON.parse(localStorage.getItem("zen_custom_playlists") || "[]");
  let ytmPlaylists = [];
  let pendingTrackToAdd = null;

  function persistLibrary() {
    localStorage.setItem("zen_liked_tracks", JSON.stringify(likedTracks));
    localStorage.setItem("zen_custom_playlists", JSON.stringify(customPlaylists));
  }

  function applySettings() {
    document.documentElement.style.setProperty("--glass-blur", settings.reducedBlur ? "8px" : "26px");
    $("meshBg").classList.toggle("off", !settings.ambientMesh);
    $("nerdStatsLine").classList.toggle("hidden", !settings.nerdStats);
    $("settingQuality").value = settings.quality;
    $("settingReducedBlur").checked = settings.reducedBlur;
    $("settingAmbientMesh").checked = settings.ambientMesh;
    $("settingAutoplay").checked = settings.autoplay;
    $("settingCrossfade").value = String(settings.crossfade);
    $("settingNerdStats").checked = settings.nerdStats;
    $("settingShareHistory").checked = settings.shareHistory;
    $("settingRpcEnabled").checked = settings.rpcEnabled;
    $("settingRpcType").value = settings.rpcType;
    $("settingRpcAppId").value = settings.rpcAppId;
    $("rpcPreviewVerb").textContent = `${settings.rpcType} Zen`;
    localStorage.setItem("zen_web_settings", JSON.stringify(settings));
    broadcastDiscordRpc();
  }

  const state = {
    extReady: false,
    view: "home",
    queue: [],
    index: -1,
    pending: new Map()
  };

  function shuffle(arr) {
    const a = [...arr];
    for (let i = a.length - 1; i > 0; i--) {
      const j = Math.floor(Math.random() * (i + 1));
      [a[i], a[j]] = [a[j], a[i]];
    }
    return a;
  }

  // Discord RPC Localhost WebSocket Bridge
  let rpcSocket = null;
  function broadcastDiscordRpc() {
    const track = state.queue[state.index];
    $("rpcPreviewTitle").textContent = track ? track.title : "Not Playing";
    $("rpcPreviewArtist").textContent = track ? track.artist : "Zen Web Player";
    $("rpcPreviewArt").src = track?.artwork || "./favicon.png";

    if (!settings.rpcEnabled) {
      if (rpcSocket) { rpcSocket.close(); rpcSocket = null; }
      $("rpcBridgeStatus").textContent = "Disabled — toggle on to broadcast";
      return;
    }
    const payload = JSON.stringify({
      appId: settings.rpcAppId || "1575110541645455441",
      type: settings.rpcType,
      playing: !audio.paused && Boolean(track),
      title: track?.title || "Idle",
      artist: track?.artist || "Zen Web Player",
      artwork: track?.artwork || "",
      positionMs: Math.round((audio.currentTime || 0) * 1000),
      durationMs: Math.round((audio.duration || 0) * 1000)
    });
    if (rpcSocket && rpcSocket.readyState === WebSocket.OPEN) {
      rpcSocket.send(payload);
      return;
    }
    try {
      rpcSocket = new WebSocket("ws://127.0.0.1:6463");
      rpcSocket.onopen = () => {
        $("rpcBridgeStatus").textContent = "Connected to desktop Discord RPC bridge";
        rpcSocket.send(payload);
      };
      rpcSocket.onerror = () => {
        $("rpcBridgeStatus").textContent = "Waiting for local bridge (ws://127.0.0.1:6463)";
      };
    } catch (_) {}
  }

  $("downloadRpcBridgeBtn").onclick = () => {
    const script = `// Run with: node zen-discord-rpc.mjs (requires: npm i discord-rpc ws)\nimport { WebSocketServer } from "ws";\nimport RPC from "discord-rpc";\nconst wss = new WebSocketServer({ port: 6463, host: "127.0.0.1" });\nlet client = null, currentId = null;\nwss.on("connection", (ws) => {\n  ws.on("message", async (raw) => {\n    const d = JSON.parse(raw.toString());\n    if (!client || currentId !== d.appId) {\n      currentId = d.appId;\n      client = new RPC.Client({ transport: "ipc" });\n      await client.login({ clientId: currentId }).catch(() => {});\n    }\n    if (!client) return;\n    if (!d.playing) { client.clearActivity().catch(() => {}); return; }\n    client.setActivity({\n      type: d.type === "Playing" ? 0 : 2,\n      details: d.title,\n      state: d.artist,\n      largeImageKey: d.artwork || "zen_logo",\n      largeImageText: "Zen Web Player"\n    }).catch(() => {});\n  });\n});\nconsole.log("Zen Discord RPC Bridge listening on ws://127.0.0.1:6463");\n`;
    const a = document.createElement("a");
    a.href = URL.createObjectURL(new Blob([script], { type: "text/javascript" }));
    a.download = "zen-discord-rpc.mjs";
    a.click();
  };

  // Extension postMessage RPC bridge
  window.addEventListener("message", (ev) => {
    const msg = ev.data;
    if (!msg || msg.source !== "zen-extension") return;
    if (msg.type === "ZEN_EXT_READY") {
      if (!state.extReady) {
        state.extReady = true;
        setExtConnectedUI();
        syncYtmLibrary();
        loadHomeFeed();
      }
    } else if (msg.id && state.pending.has(msg.id)) {
      const { resolve, reject } = state.pending.get(msg.id);
      state.pending.delete(msg.id);
      msg.error ? reject(new Error(msg.error)) : resolve(msg.payload);
    }
  });

  function setExtConnectedUI() {
    $("sidebarExtDot").classList.add("connected");
    $("topExtDot").classList.add("connected");
    $("topExtLabel").textContent = "Connected";
    $("settingsExtStatus").textContent = "Installed & Connected";
    $("settingsYtmStatus").textContent = "Connected";
    $("setupBanner").classList.add("hidden");
  }

  function callExt(type, payload = {}) {
    return new Promise((resolve, reject) => {
      if (!state.extReady) return reject(new Error("Extension not connected"));
      const id = crypto.randomUUID();
      state.pending.set(id, { resolve, reject });
      window.postMessage({ source: "zen-web", id, type, payload }, "*");
      setTimeout(() => {
        if (state.pending.has(id)) {
          state.pending.delete(id);
          reject(new Error("Extension timed out"));
        }
      }, 15000);
    });
  }
  window.postMessage({ source: "zen-web", type: "ZEN_PING" }, "*");

  async function syncYtmLibrary() {
    if (!state.extReady) return;
    try {
      const { signedIn, playlists } = await callExt("GET_LIBRARY");
      ytmPlaylists = playlists || [];
      $("settingsYtmStatus").textContent = signedIn ? `Synced (${ytmPlaylists.length} playlists)` : "Signed out on music.youtube.com";
      if (state.view === "playlists") renderPlaylistsView();
    } catch (_) {}
  }

  async function fetchPublicCatalog(query, limit = 6) {
    const res = await fetch(`https://itunes.apple.com/search?term=${encodeURIComponent(query)}&entity=song&limit=${limit}`);
    const data = await res.json();
    return (data.results || []).map((r) => ({
      videoId: null,
      title: r.trackName,
      artist: r.artistName,
      artwork: (r.artworkUrl100 || "").replace("100x100bb", "600x600bb")
    }));
  }

  // Web Audio 5-Band EQ
  let audioCtx, filters = [];
  function ensureEq() {
    if (audioCtx) return;
    audioCtx = new (window.AudioContext || window.webkitAudioContext)();
    const src = audioCtx.createMediaElementSource(audio);
    const freqs = [60, 230, 910, 3600, 14000];
    filters = freqs.map((freq) => {
      const bq = audioCtx.createBiquadFilter();
      bq.type = "peaking";
      bq.frequency.value = freq;
      bq.Q.value = 1.1;
      bq.gain.value = 0;
      return bq;
    });
    src.connect(filters[0]);
    for (let i = 0; i < filters.length - 1; i++) filters[i].connect(filters[i + 1]);
    filters[filters.length - 1].connect(audioCtx.destination);
  }

  ["60Hz", "230Hz", "910Hz", "3.6k", "14k"].forEach((label, idx) => {
    const div = document.createElement("div");
    div.innerHTML = `<input type="range" min="-12" max="12" step="1" value="0" /><div style="font-size:11px;color:var(--text-secondary);margin-top:8px;">${label}</div>`;
    div.querySelector("input").oninput = (e) => {
      ensureEq();
      filters[idx].gain.value = Number(e.target.value);
    };
    $("eqSliders").appendChild(div);
  });

  function updateMeshFromArt(url) {
    if (!url || !settings.ambientMesh) return;
    const img = new Image();
    img.crossOrigin = "anonymous";
    img.onload = () => {
      try {
        const c = document.createElement("canvas");
        c.width = c.height = 16;
        const ctx = c.getContext("2d");
        ctx.drawImage(img, 0, 0, 16, 16);
        const d = ctx.getImageData(0, 0, 16, 16).data;
        const lum = (o, a) => {
          const v = Math.min(255, Math.round(0.299 * d[o] + 0.587 * d[o + 1] + 0.114 * d[o + 2]) + 40);
          return `rgba(${v}, ${v}, ${v}, ${a})`;
        };
        $("meshBg").style.setProperty("--m1", lum(36, 0.16));
        $("meshBg").style.setProperty("--m2", lum(480, 0.12));
        $("meshBg").style.setProperty("--m3", lum(860, 0.10));
      } catch (_) {}
    };
    img.src = url;
  }

  function isLiked(track) {
    return likedTracks.some((t) => (t.videoId && t.videoId === track.videoId) || (t.title === track.title && t.artist === track.artist));
  }

  function toggleLike(track) {
    if (isLiked(track)) {
      likedTracks = likedTracks.filter((t) => !((t.videoId && t.videoId === track.videoId) || (t.title === track.title && t.artist === track.artist)));
    } else {
      likedTracks.unshift(track);
    }
    persistLibrary();
    if (state.view === "liked") renderLikedView();
    else renderQuickGrid(state.queue);
  }

  function openAddToPlaylist(track) {
    pendingTrackToAdd = track;
    $("plModalTitle").textContent = `Add "${track.title}"`;
    renderPlaylistPicker();
    $("playlistModal").classList.add("open");
  }

  function renderPlaylistPicker() {
    const list = $("plPickerList");
    if (!customPlaylists.length) {
      list.innerHTML = `<div style="font-size:13px;color:var(--text-secondary);padding:8px 2px;">Create a playlist above to add tracks.</div>`;
      return;
    }
    list.innerHTML = customPlaylists.map((pl, idx) => `
      <div class="song-row" data-pl-pick="${idx}">
        <div class="art-wrap" style="width:40px;height:40px;"><img src="${pl.tracks[0]?.artwork || "./favicon.png"}" alt="" /></div>
        <div class="song-meta">
          <div class="song-title">${pl.name}</div>
          <div class="song-artist">${pl.tracks.length} tracks</div>
        </div>
      </div>
    `).join("");
    list.querySelectorAll("[data-pl-pick]").forEach((el) => {
      el.onclick = () => {
        const pl = customPlaylists[Number(el.dataset.plPick)];
        if (pendingTrackToAdd && !pl.tracks.some((t) => t.title === pendingTrackToAdd.title && t.artist === pendingTrackToAdd.artist)) {
          pl.tracks.push(pendingTrackToAdd);
          persistLibrary();
        }
        $("playlistModal").classList.remove("open");
        if (state.view === "playlists") renderPlaylistsView();
      };
    });
  }

  function renderHero(items) {
    $("heroGrid").innerHTML = items.slice(0, 3).map((t, i) => `
      <div class="hero-card" data-hero="${i}">
        <img class="hero-card-bg" src="${t.artwork}" alt="" />
        <div class="hero-tag">${t.tag || "Featured Stream"}</div>
        <div class="hero-card-content">
          <img class="hero-card-art" src="${t.artwork}" alt="" />
          <div style="min-width:0;">
            <div style="font-size:16px;font-weight:600;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;">${t.title}</div>
            <div style="font-size:13px;color:rgba(255,255,255,0.68);margin-top:3px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;">${t.artist}</div>
          </div>
        </div>
      </div>
    `).join("");
    $("heroGrid").querySelectorAll(".hero-card").forEach((card) => {
      card.onclick = () => {
        state.queue = items;
        playAt(Number(card.dataset.hero));
      };
    });
  }

  function renderQuickGrid(tracks) {
    state.queue = tracks;
    $("quickGrid").innerHTML = tracks.slice(0, 18).map((t, i) => {
      const liked = isLiked(t);
      return `
      <div class="song-row ${i === state.index ? "playing" : ""}" data-qi="${i}">
        <div class="art-wrap">
          <img src="${t.artwork}" alt="" />
          <div class="art-play-badge">
            <svg width="16" height="16" viewBox="0 0 24 24" fill="#fff"><polygon points="6 3 20 12 6 21 6 3"/></svg>
          </div>
        </div>
        <div class="song-meta">
          <div class="song-title">${t.title}</div>
          <div class="song-artist">${t.artist}</div>
        </div>
        <div class="row-actions ${liked ? "has-liked" : ""}">
          <button class="mini-act-btn ${liked ? "liked" : ""}" data-like="${i}" title="Like">${liked ? "♥" : "♡"}</button>
          <button class="mini-act-btn" data-addpl="${i}" title="Add to Playlist">+</button>
        </div>
      </div>`;
    }).join("");
    $("quickGrid").querySelectorAll(".song-row").forEach((row) => {
      row.onclick = () => playAt(Number(row.dataset.qi));
    });
    $("quickGrid").querySelectorAll("[data-like]").forEach((btn) => {
      btn.onclick = (e) => { e.stopPropagation(); toggleLike(tracks[Number(btn.dataset.like)]); };
    });
    $("quickGrid").querySelectorAll("[data-addpl]").forEach((btn) => {
      btn.onclick = (e) => { e.stopPropagation(); openAddToPlaylist(tracks[Number(btn.dataset.addpl)]); };
    });
    renderQueuePanel();
  }

  function renderCardShelf(tracks) {
    $("cardShelf").innerHTML = tracks.map((t, i) => `
      <div class="media-card" data-ci="${i}">
        <div class="media-card-art">
          <img src="${t.artwork}" alt="" />
          <div class="card-fab">
            <svg width="16" height="16" viewBox="0 0 24 24" fill="currentColor"><polygon points="6 3 20 12 6 21 6 3"/></svg>
          </div>
        </div>
        <div class="media-card-title">${t.title}</div>
        <div class="media-card-sub">${t.artist}</div>
      </div>
    `).join("");
    $("cardShelf").querySelectorAll(".media-card").forEach((card) => {
      card.onclick = () => {
        state.queue = tracks;
        playAt(Number(card.dataset.ci));
      };
    });
  }

  function renderQueuePanel() {
    $("queueBox").innerHTML = state.queue.map((t, i) => `
      <div class="song-row ${i === state.index ? "playing" : ""}" data-qpi="${i}">
        <div class="art-wrap" style="width:40px;height:40px;"><img src="${t.artwork}" alt="" /></div>
        <div class="song-meta">
          <div class="song-title">${t.title}</div>
          <div class="song-artist">${t.artist}</div>
        </div>
      </div>
    `).join("");
    $("queueBox").querySelectorAll(".song-row").forEach((el) => {
      el.onclick = () => playAt(Number(el.dataset.qpi));
    });
  }

  async function renderLikedView() {
    $("heroSection").style.display = "none";
    $("playlistsSection").style.display = "none";
    $("shelfSection").style.display = "none";
    $("quickSection").style.display = "block";
    $("quickTitle").textContent = "Liked Music";
    if (state.extReady) {
      try {
        const { tracks } = await callExt("GET_PLAYLIST", { browseId: "FEmusic_liked_videos" });
        const merged = [...likedTracks];
        (tracks || []).forEach((t) => {
          if (!merged.some((m) => m.videoId === t.videoId)) merged.push(t);
        });
        $("quickSub").textContent = `${merged.length} songs`;
        renderQuickGrid(merged);
        return;
      } catch (_) {}
    }
    $("quickSub").textContent = `${likedTracks.length} songs`;
    renderQuickGrid(likedTracks);
  }

  function renderPlaylistsView() {
    $("heroSection").style.display = "none";
    $("shelfSection").style.display = "none";
    $("quickSection").style.display = "none";
    $("playlistsSection").style.display = "block";

    const allCards = [
      { id: "liked", title: "Liked Music", sub: `${likedTracks.length} saved songs`, artwork: likedTracks[0]?.artwork || "./favicon.png", isLikedCard: true },
      ...customPlaylists.map((pl, idx) => ({
        id: `custom-${idx}`,
        customIdx: idx,
        title: pl.name,
        sub: `${pl.tracks.length} tracks`,
        artwork: pl.tracks[0]?.artwork || "./favicon.png"
      })),
      ...ytmPlaylists.map((pl) => ({
        id: pl.browseId,
        browseId: pl.browseId,
        title: pl.title,
        sub: pl.subtitle || "YouTube Music",
        artwork: pl.artwork || "./favicon.png"
      }))
    ];

    $("playlistsGrid").innerHTML = allCards.map((c, i) => `
      <div class="media-card" data-plcard="${i}">
        <div class="media-card-art">
          <img src="${c.artwork}" alt="" />
          <div class="card-fab">
            <svg width="16" height="16" viewBox="0 0 24 24" fill="currentColor"><polygon points="6 3 20 12 6 21 6 3"/></svg>
          </div>
        </div>
        <div class="media-card-title">${c.title}</div>
        <div class="media-card-sub">${c.sub}</div>
      </div>
    `).join("");

    $("playlistsGrid").querySelectorAll("[data-plcard]").forEach((el) => {
      el.onclick = async () => {
        const card = allCards[Number(el.dataset.plcard)];
        if (card.isLikedCard) return renderLikedView();
        $("playlistsSection").style.display = "none";
        $("quickSection").style.display = "block";
        $("quickTitle").textContent = card.title;
        if (card.customIdx !== undefined) {
          const tracks = customPlaylists[card.customIdx].tracks;
          $("quickSub").textContent = `${tracks.length} tracks`;
          renderQuickGrid(tracks);
        } else if (card.browseId && state.extReady) {
          $("quickSub").textContent = "Loading playlist…";
          const { tracks } = await callExt("GET_PLAYLIST", { browseId: card.browseId });
          $("quickSub").textContent = `${(tracks || []).length} tracks`;
          renderQuickGrid(tracks || []);
        }
      };
    });
  }

  async function playAt(idx) {
    const track = state.queue[idx];
    if (!track) return;
    if (!state.extReady || !track.videoId) {
      $("extModal").classList.add("open");
      return;
    }
    state.index = idx;

    $("miniCover").src = $("sheetArt").src = track.artwork || "./favicon.png";
    $("miniTitle").textContent = $("sheetTitle").textContent = track.title;
    $("miniArtist").textContent = $("sheetArtist").textContent = track.artist;
    $("sheetAddPlBtn").onclick = () => openAddToPlaylist(track);
    updateMeshFromArt(track.artwork);
    renderQuickGrid(state.queue);

    ensureEq();
    if (audioCtx.state === "suspended") await audioCtx.resume();

    const info = await callExt("RESOLVE_STREAM", {
      videoId: track.videoId,
      quality: settings.quality
    });
    const kbps = Math.round((info.bitrate || 128000) / 1000);
    const khz = ((Number(info.sampleRate) || 48000) / 1000).toFixed(1);
    $("nerdStatsLine").textContent = `${info.codec || "opus"} · ${kbps} kbps · ${khz} kHz`;

    audio.src = info.streamUrl;
    audio.volume = Number($("volSlider").value);
    await audio.play();
    broadcastDiscordRpc();
  }

  async function loadHomeFeed() {
    $("heroSection").style.display = "block";
    $("quickSection").style.display = "block";
    $("shelfSection").style.display = "block";
    $("playlistsSection").style.display = "none";

    const seeds = shuffle(DISCOVERY_POOL).slice(0, 6);
    $("quickTitle").textContent = "Quick Picks";
    $("quickSub").textContent = state.extReady ? "Mixed from YouTube Music" : "Connect extension to stream";
    try {
      const batches = await Promise.all(
        seeds.map((q) =>
          state.extReady
            ? callExt("SEARCH_YTM", { query: q }).then((r) => (r.tracks || []).slice(0, 4)).catch(() => [])
            : fetchPublicCatalog(q, 4).catch(() => [])
        )
      );
      const seen = new Set();
      const mixed = shuffle(batches.flat()).filter((t) => {
        const key = `${t.title.toLowerCase()}|${t.artist.toLowerCase()}`;
        if (seen.has(key)) return false;
        seen.add(key);
        return true;
      });
      if (mixed.length) {
        renderHero(mixed.slice(0, 3).map((t, i) => ({ ...t, tag: ["Top Pick", "Featured Mix", "Trending"][i] })));
        renderQuickGrid(mixed.slice(0, 12));
        renderCardShelf(mixed.slice(3, 15));
      }
    } catch (e) {
      $("quickSub").textContent = e.message;
    }
  }

  async function runSearch(query) {
    switchView("home", false);
    if (!query.trim()) return loadHomeFeed();
    $("pageHeading").textContent = "Search";
    $("quickTitle").textContent = `Top Results for "${query}"`;
    $("quickSub").textContent = state.extReady ? "YouTube Music" : "Connect extension to stream";
    const tracks = state.extReady
      ? (await callExt("SEARCH_YTM", { query })).tracks
      : await fetchPublicCatalog(query, 15);
    renderHero((tracks || []).slice(0, 3).map((t) => ({ ...t, tag: "Top Match" })));
    renderQuickGrid(tracks || []);
    renderCardShelf((tracks || []).slice(3));
  }

  function switchView(view, triggerLoad = true) {
    state.view = view;
    document.querySelectorAll(".nav-item, .sidebar-gear-btn").forEach((n) => n.classList.remove("active"));
    document.querySelectorAll(`[data-view="${view}"]`).forEach((n) => n.classList.add("active"));

    const isSettings = view === "settings";
    $("browseContainer").style.display = isSettings ? "none" : "block";
    $("settingsPage").style.display = isSettings ? "block" : "none";

    if (isSettings) {
      $("pageHeading").textContent = "Settings";
      broadcastDiscordRpc();
      return;
    }
    if (view === "liked") {
      $("pageHeading").textContent = "Liked Music";
      if (triggerLoad) renderLikedView();
    } else if (view === "playlists") {
      $("pageHeading").textContent = "Playlists";
      if (triggerLoad) renderPlaylistsView();
    } else if (view === "explore") {
      $("pageHeading").textContent = "Explore";
      if (triggerLoad) loadHomeFeed();
    } else {
      $("pageHeading").textContent = "Listen Now";
      if (triggerLoad) loadHomeFeed();
    }
  }

  document.querySelectorAll("[data-view]").forEach((btn) => {
    btn.onclick = () => switchView(btn.dataset.view, true);
  });

  // Playlist creation & YTM URL import
  function promptCreatePlaylist() {
    pendingTrackToAdd = null;
    $("plModalTitle").textContent = "New Playlist";
    renderPlaylistPicker();
    $("playlistModal").classList.add("open");
  }
  $("newPlaylistBtn").onclick = $("createPlActionBtn").onclick = promptCreatePlaylist;
  $("closePlModalBtn").onclick = () => $("playlistModal").classList.remove("open");
  $("saveNewPlBtn").onclick = () => {
    const name = $("newPlNameInput").value.trim();
    if (!name) return;
    customPlaylists.unshift({ name, tracks: pendingTrackToAdd ? [pendingTrackToAdd] : [] });
    $("newPlNameInput").value = "";
    persistLibrary();
    renderPlaylistPicker();
    if (pendingTrackToAdd) $("playlistModal").classList.remove("open");
    if (state.view === "playlists") renderPlaylistsView();
  };

  $("importPlActionBtn").onclick = async () => {
    if (!state.extReady) return $("extModal").classList.add("open");
    const url = prompt("Paste a YouTube Music playlist URL or ID:");
    if (!url) return;
    const match = url.match(/[?&]list=([a-zA-Z0-9_-]+)/);
    const listId = match ? match[1] : url.trim();
    const { tracks } = await callExt("GET_PLAYLIST", { browseId: listId });
    if (tracks && tracks.length) {
      customPlaylists.unshift({ name: `Imported Playlist (${tracks.length})`, tracks });
      persistLibrary();
      renderPlaylistsView();
    }
  };

  $("shuffleMixBtn").onclick = () => loadHomeFeed();

  let timer;
  const onSearchInput = (e) => {
    clearTimeout(timer);
    timer = setTimeout(() => runSearch(e.target.value), 360);
  };
  $("desktopSearch").addEventListener("input", onSearchInput);
  $("mobileSearch").addEventListener("input", onSearchInput);

  const togglePlay = () => (audio.paused ? audio.play() : audio.pause());
  $("miniPlayBtn").onclick = $("sheetPlayBtn").onclick = (e) => { e.stopPropagation(); togglePlay(); };
  $("miniNextBtn").onclick = $("sheetNextBtn").onclick = (e) => { e.stopPropagation(); if (state.queue.length) playAt((state.index + 1) % state.queue.length); };
  $("miniPrevBtn").onclick = $("sheetPrevBtn").onclick = (e) => { e.stopPropagation(); if (state.queue.length) playAt((state.index - 1 + state.queue.length) % state.queue.length); };

  $("miniBar").onclick = () => $("playerSheet").classList.add("open");
  $("closeSheetBtn").onclick = $("sheetCloseIcon").onclick = () => $("playerSheet").classList.remove("open");

  $("openEqBtn").onclick = () => $("eqModal").classList.add("open");
  $("closeEqBtn").onclick = () => $("eqModal").classList.remove("open");
  $("openExtModalBtn").onclick = $("topExtChip").onclick = $("bannerSetupBtn").onclick = $("settingsExtRow").onclick = () => $("extModal").classList.add("open");
  $("closeExtBtn").onclick = $("doneExtBtn").onclick = () => $("extModal").classList.remove("open");
  $("settingsYtmRow").onclick = () => {
    if (!state.extReady) $("extModal").classList.add("open");
    else syncYtmLibrary();
  };

  // Settings bindings
  $("settingQuality").onchange = (e) => { settings.quality = e.target.value; applySettings(); };
  $("settingAutoplay").onchange = (e) => { settings.autoplay = e.target.checked; applySettings(); };
  $("settingCrossfade").onchange = (e) => { settings.crossfade = Number(e.target.value); applySettings(); };
  $("settingNerdStats").onchange = (e) => { settings.nerdStats = e.target.checked; applySettings(); };
  $("settingShareHistory").onchange = (e) => { settings.shareHistory = e.target.checked; applySettings(); };
  $("settingReducedBlur").onchange = (e) => { settings.reducedBlur = e.target.checked; applySettings(); };
  $("settingAmbientMesh").onchange = (e) => { settings.ambientMesh = e.target.checked; applySettings(); };
  $("settingRpcEnabled").onchange = (e) => { settings.rpcEnabled = e.target.checked; applySettings(); };
  $("settingRpcType").onchange = (e) => { settings.rpcType = e.target.value; applySettings(); };
  $("settingRpcAppId").onchange = (e) => { settings.rpcAppId = e.target.value.trim() || "1575110541645455441"; applySettings(); };

  $("volSlider").oninput = (e) => { audio.volume = Number(e.target.value); };
  $("speedSlider").oninput = (e) => {
    audio.playbackRate = Number(e.target.value);
    $("speedReadout").textContent = `${audio.playbackRate.toFixed(2)}×`;
  };

  const fmt = (s) => `${Math.floor(s / 60)}:${String(Math.floor(s % 60)).padStart(2, "0")}`;
  audio.addEventListener("play", () => {
    $("miniPlayIcon").innerHTML = $("sheetPlayIcon").innerHTML = PAUSE_SVG;
    $("playerSheet").classList.add("is-playing");
    broadcastDiscordRpc();
  });
  audio.addEventListener("pause", () => {
    $("miniPlayIcon").innerHTML = $("sheetPlayIcon").innerHTML = PLAY_SVG;
    $("playerSheet").classList.remove("is-playing");
    broadcastDiscordRpc();
  });
  audio.addEventListener("ended", () => {
    if (settings.autoplay) $("sheetNextBtn").click();
  });
  audio.addEventListener("timeupdate", () => {
    if (!audio.duration) return;
    const ratio = audio.currentTime / audio.duration;
    $("scrubber").value = Math.round(ratio * 1000);
    $("miniProgressFill").style.width = `${(ratio * 100).toFixed(2)}%`;
    $("curTime").textContent = fmt(audio.currentTime);
    $("durTime").textContent = fmt(audio.duration);

    if (settings.crossfade > 0) {
      const remaining = audio.duration - audio.currentTime;
      const baseVol = Number($("volSlider").value);
      audio.volume = remaining < settings.crossfade ? Math.max(0.05, baseVol * (remaining / settings.crossfade)) : baseVol;
    }
  });
  $("scrubber").oninput = (e) => {
    if (audio.duration) audio.currentTime = (Number(e.target.value) / 1000) * audio.duration;
  };

  applySettings();
  loadHomeFeed();
})();
