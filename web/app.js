(() => {
  const $ = (id) => document.getElementById(id);
  const audio = $("audioEl");
  const state = {
    extReady: false,
    tab: "home",
    queue: [],
    index: -1,
    lyrics: [],
    pending: new Map(),
  };

  // Extension postMessage RPC bridge
  window.addEventListener("message", (ev) => {
    const msg = ev.data;
    if (!msg || msg.source !== "zen-extension") return;
    if (msg.type === "ZEN_EXT_READY") {
      state.extReady = true;
      $("extDot").classList.add("ok");
      $("extText").textContent = "Extension Connected";
      if (!state.queue.length) runSearch("trending songs");
    } else if (msg.id && state.pending.has(msg.id)) {
      const { resolve, reject } = state.pending.get(msg.id);
      state.pending.delete(msg.id);
      msg.error ? reject(new Error(msg.error)) : resolve(msg.payload);
    }
  });

  function callExt(type, payload = {}) {
    return new Promise((resolve, reject) => {
      if (!state.extReady) return reject(new Error("Install and enable the Zen Companion Extension in web/extension/"));
      const id = crypto.randomUUID();
      state.pending.set(id, { resolve, reject });
      window.postMessage({ source: "zen-web", id, type, payload }, "*");
      setTimeout(() => {
        if (state.pending.has(id)) {
          state.pending.delete(id);
          reject(new Error("Extension request timed out"));
        }
      }, 15000);
    });
  }
  window.postMessage({ source: "zen-web", type: "ZEN_PING" }, "*");

  // IndexedDB Offline Cache
  const dbPromise = new Promise((resolve) => {
    const req = indexedDB.open("zen-offline", 1);
    req.onupgradeneeded = () => req.result.createObjectStore("tracks", { keyPath: "videoId" });
    req.onsuccess = () => resolve(req.result);
  });

  async function saveOffline(track, url) {
    const res = await fetch(url);
    const blob = await res.blob();
    const db = await dbPromise;
    await new Promise((r, j) => {
      const tx = db.transaction("tracks", "readwrite");
      tx.objectStore("tracks").put({ ...track, blob });
      tx.oncomplete = r; tx.onerror = j;
    });
    $("offlineSaveBtn").textContent = "✓";
  }

  async function getOfflineTracks() {
    const db = await dbPromise;
    return new Promise((r) => {
      const req = db.transaction("tracks", "readonly").objectStore("tracks").getAll();
      req.onsuccess = () => r(req.result || []);
    });
  }

  // Web Audio 5-Band Equalizer
  let audioCtx, filters = [];
  function ensureEq() {
    if (audioCtx) return;
    audioCtx = new (window.AudioContext || window.webkitAudioContext)();
    const src = audioCtx.createMediaElementSource(audio);
    const freqs = [60, 230, 910, 3600, 14000];
    filters = freqs.map((freq) => {
      const bq = audioCtx.createBiquadFilter();
      bq.type = "peaking"; bq.frequency.value = freq; bq.Q.value = 1.1; bq.gain.value = 0;
      return bq;
    });
    src.connect(filters[0]);
    for (let i = 0; i < filters.length - 1; i++) filters[i].connect(filters[i + 1]);
    filters[filters.length - 1].connect(audioCtx.destination);
  }

  const eqContainer = $("eqBands");
  ["60Hz", "230Hz", "910Hz", "3.6k", "14k"].forEach((label, idx) => {
    const wrap = document.createElement("div");
    wrap.innerHTML = `<input type="range" min="-12" max="12" step="1" value="0" data-band="${idx}" /><div style="font-size:11px;color:var(--zen-text-secondary);margin-top:6px;">${label}</div>`;
    wrap.querySelector("input").addEventListener("input", (e) => {
      ensureEq();
      filters[idx].gain.value = Number(e.target.value);
    });
    eqContainer.appendChild(wrap);
  });

  // Dynamic Album-Art Mesh Tint
  function tintMesh(artUrl) {
    const img = new Image();
    img.crossOrigin = "anonymous";
    img.onload = () => {
      try {
        const c = document.createElement("canvas");
        c.width = c.height = 16;
        const ctx = c.getContext("2d");
        ctx.drawImage(img, 0, 0, 16, 16);
        const d = ctx.getImageData(0, 0, 16, 16).data;
        const pick = (i) => `rgba(${d[i]}, ${d[i+1]}, ${d[i+2]}, 0.34)`;
        $("meshBg").style.setProperty("--mesh-1", pick(20));
        $("meshBg").style.setProperty("--mesh-2", pick(520));
        $("meshBg").style.setProperty("--mesh-3", pick(880));
      } catch (_) {}
    };
    img.src = artUrl;
  }

  // Synced Lyrics Fetcher (LRCLIB)
  async function loadLyrics(track) {
    state.lyrics = [];
    $("lyricsBox").innerHTML = `<div class="zen-lyric-line active">Loading lyrics…</div>`;
    try {
      const q = new URLSearchParams({ track_name: track.title, artist_name: track.artist });
      const res = await fetch(`https://lrclib.net/api/get?${q}`);
      const data = await res.json();
      const raw = data.syncedLyrics || "";
      state.lyrics = raw.split("\n").map((line) => {
        const m = line.match(/^\[(\d+):(\d+(?:\.\d+)?)\]\s*(.*)$/);
        return m ? { time: Number(m[1]) * 60 + Number(m[2]), text: m[3] || "•••" } : null;
      }).filter(Boolean);
      if (!state.lyrics.length) throw new Error("No synced lyrics");
      $("lyricsBox").innerHTML = state.lyrics
        .map((l, i) => `<div class="zen-lyric-line" data-idx="${i}">${l.text}</div>`)
        .join("");
      $("lyricsBox").querySelectorAll(".zen-lyric-line").forEach((el) => {
        el.onclick = () => { audio.currentTime = state.lyrics[Number(el.dataset.idx)].time; };
      });
    } catch (_) {
      $("lyricsBox").innerHTML = `<div class="zen-lyric-line active">${track.title}</div><div class="zen-lyric-line">${track.artist}</div>`;
    }
  }

  function renderTracks(tracks) {
    state.queue = tracks;
    const list = $("trackList");
    if (!tracks.length) {
      list.innerHTML = `<div style="color:var(--zen-text-secondary);padding:16px 4px;">No tracks loaded yet. Load <code>web/extension</code> in your browser and search above.</div>`;
      return;
    }
    list.innerHTML = tracks.map((t, i) => `
      <div class="zen-track-row ${i === state.index ? "active" : ""}" data-i="${i}">
        <img class="zen-thumb" src="${t.artwork || ""}" alt="" />
        <div class="zen-track-meta">
          <div class="zen-track-title">${t.title}</div>
          <div class="zen-track-artist">${t.artist}</div>
        </div>
      </div>
    `).join("");
    list.querySelectorAll(".zen-track-row").forEach((row) => {
      row.onclick = () => playAt(Number(row.dataset.i));
    });
  }

  async function playAt(idx) {
    const track = state.queue[idx];
    if (!track) return;
    state.index = idx;
    renderTracks(state.queue);
    $("miniPlayer").classList.remove("hidden");
    $("miniArt").src = $("heroArt").src = track.artwork || "";
    $("miniTitle").textContent = $("heroTitle").textContent = track.title;
    $("miniArtist").textContent = $("heroArtist").textContent = track.artist;
    $("offlineSaveBtn").textContent = "↓";
    if (track.artwork) tintMesh(track.artwork);
    loadLyrics(track);

    ensureEq();
    if (audioCtx.state === "suspended") await audioCtx.resume();

    if (track.blob) {
      audio.src = URL.createObjectURL(track.blob);
      audio.play();
      $("offlineSaveBtn").textContent = "✓";
      return;
    }
    const { streamUrl } = await callExt("RESOLVE_STREAM", { videoId: track.videoId });
    audio.src = streamUrl;
    await audio.play();
    $("offlineSaveBtn").onclick = () => saveOffline(track, streamUrl);
  }

  async function runSearch(query) {
    if (!query.trim()) return;
    $("sectionTitle").textContent = `Results for "${query}"`;
    const { tracks } = await callExt("SEARCH_YTM", { query });
    renderTracks(tracks || []);
  }

  // UI Wiring & Tab Indicator
  function moveIndicator(btn) {
    const ind = $("tabIndicator");
    ind.style.width = `${btn.offsetWidth}px`;
    ind.style.transform = `translateX(${btn.offsetLeft - 4}px)`;
  }
  moveIndicator(document.querySelector(".zen-tab-btn.active"));

  document.querySelectorAll(".zen-tab-btn").forEach((btn) => {
    btn.onclick = async () => {
      document.querySelectorAll(".zen-tab-btn").forEach((b) => b.classList.remove("active"));
      btn.classList.add("active");
      moveIndicator(btn);
      state.tab = btn.dataset.tab;
      if (state.tab === "library") {
        $("pageTitle").textContent = "Offline Library";
        $("sectionTitle").textContent = "Saved in Browser";
        renderTracks(await getOfflineTracks());
      } else {
        $("pageTitle").textContent = "Listen Now";
        $("sectionTitle").textContent = "Quick Picks";
        if (state.extReady) runSearch($("searchInput").value || "trending songs");
      }
    };
  });

  let searchTimer;
  $("searchInput").addEventListener("input", (e) => {
    clearTimeout(searchTimer);
    searchTimer = setTimeout(() => runSearch(e.target.value), 380);
  });
  $("searchCircleBtn").onclick = () => { $("searchInput").focus(); window.scrollTo({ top: 0, behavior: "smooth" }); };

  const togglePlay = () => (audio.paused ? audio.play() : audio.pause());
  $("playPauseBtn").onclick = $("miniPlayBtn").onclick = (e) => { e.stopPropagation(); togglePlay(); };
  $("nextBtn").onclick = $("miniNextBtn").onclick = (e) => { e.stopPropagation(); if (state.queue.length) playAt((state.index + 1) % state.queue.length); };
  $("prevBtn").onclick = () => { if (state.queue.length) playAt((state.index - 1 + state.queue.length) % state.queue.length); };
  $("miniPlayer").onclick = () => $("playerSheet").classList.add("open");
  $("closeSheetBtn").onclick = () => $("playerSheet").classList.remove("open");
  $("eqBtn").onclick = () => $("eqModal").classList.add("open");
  $("closeEqBtn").onclick = () => $("eqModal").classList.remove("open");
  $("speedSlider").oninput = (e) => {
    audio.playbackRate = Number(e.target.value);
    $("speedVal").textContent = `${audio.playbackRate.toFixed(2)}x`;
  };

  const fmt = (s) => `${Math.floor(s / 60)}:${String(Math.floor(s % 60)).padStart(2, "0")}`;
  audio.addEventListener("play", () => { $("playPauseBtn").textContent = $("miniPlayBtn").textContent = "⏸"; });
  audio.addEventListener("pause", () => { $("playPauseBtn").textContent = $("miniPlayBtn").textContent = "▶"; });
  audio.addEventListener("ended", () => $("nextBtn").click());
  audio.addEventListener("timeupdate", () => {
    if (!audio.duration) return;
    $("scrubber").value = Math.round((audio.currentTime / audio.duration) * 1000);
    $("curTime").textContent = fmt(audio.currentTime);
    $("durTime").textContent = fmt(audio.duration);
    if (state.lyrics.length) {
      let activeIdx = 0;
      for (let i = 0; i < state.lyrics.length; i++) if (audio.currentTime >= state.lyrics[i].time) activeIdx = i;
      $("lyricsBox").querySelectorAll(".zen-lyric-line").forEach((el, idx) => {
        el.classList.toggle("active", idx === activeIdx);
        el.classList.toggle("near", Math.abs(idx - activeIdx) === 1);
        if (idx === activeIdx) el.scrollIntoView({ block: "center", behavior: "smooth" });
      });
    }
  });
  $("scrubber").oninput = (e) => { if (audio.duration) audio.currentTime = (Number(e.target.value) / 1000) * audio.duration; };
})();
