(() => {
  const $ = (id) => document.getElementById(id);
  const audio = $("audioEl");

  const PLAY_SVG = '<polygon points="6 3 20 12 6 21 6 3"/>';
  const PAUSE_SVG = '<rect x="6" y="4" width="4" height="16" rx="1"/><rect x="14" y="4" width="4" height="16" rx="1"/>';

  const monoSvg = (glyph) =>
    "data:image/svg+xml," +
    encodeURIComponent(
      `<svg xmlns="http://www.w3.org/2000/svg" width="320" height="320" viewBox="0 0 320 320">` +
      `<defs><linearGradient id="g" x1="0" y1="0" x2="1" y2="1"><stop offset="0%" stop-color="#222226"/><stop offset="100%" stop-color="#0b0b0d"/></linearGradient></defs>` +
      `<rect width="320" height="320" fill="url(#g)"/>` +
      `<circle cx="160" cy="160" r="88" fill="none" stroke="rgba(255,255,255,0.12)" stroke-width="1.5"/>` +
      `<text x="160" y="174" text-anchor="middle" fill="#ffffff" font-family="-apple-system,sans-serif" font-size="44" font-weight="600">${glyph}</text>` +
      `</svg>`
    );

  const CURATED_QUERIES = [
    "Cigarettes After Sex",
    "Radiohead",
    "Djo End of Beginning",
    "Mac DeMarco",
    "The Strokes"
  ];

  const PLACEHOLDER_SEEDS = [
    { videoId: "demo-1", title: "Connect Companion Bridge", artist: "Load web/extension in Brave or Chrome", tag: "Step 1", artwork: monoSvg("Z"), isPlaceholder: true },
    { videoId: "demo-2", title: "Direct YouTube Music Stream", artist: "Zero backend proxies or local downloads", tag: "Pure Stream", artwork: monoSvg("▶"), isPlaceholder: true },
    { videoId: "demo-3", title: "Synced Lyrics & 5-Band EQ", artist: "Real-time lyrics + Web Audio DSP", tag: "Liquid Glass", artwork: monoSvg("≡"), isPlaceholder: true }
  ];

  const state = {
    extReady: false,
    view: "home",
    queue: [],
    index: -1,
    lyrics: [],
    pending: new Map()
  };

  // Extension postMessage RPC bridge
  window.addEventListener("message", (ev) => {
    const msg = ev.data;
    if (!msg || msg.source !== "zen-extension") return;
    if (msg.type === "ZEN_EXT_READY") {
      if (!state.extReady) {
        state.extReady = true;
        setExtConnectedUI();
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
    $("sidebarExtTitle").textContent = "Companion Connected";
    $("sidebarExtSub").textContent = "YouTube Music stream active";
    $("topExtLabel").textContent = "Connected";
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

  // Monochrome Luminance Mesh Tint from Cover Art
  function updateMeshFromArt(url) {
    if (!url) return;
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

  // Synced Lyrics (LRCLIB)
  async function loadLyrics(track) {
    state.lyrics = [];
    $("lyricsBox").innerHTML = `<div class="lyric-line active">Searching synced lyrics…</div>`;
    try {
      const cleanTitle = track.title.replace(/\(.*?\)|\[.*?\]/g, "").trim();
      const q = new URLSearchParams({ track_name: cleanTitle, artist_name: track.artist });
      const res = await fetch(`https://lrclib.net/api/get?${q}`);
      if (!res.ok) throw new Error();
      const data = await res.json();
      const raw = data.syncedLyrics || "";
      state.lyrics = raw.split("\n").map((line) => {
        const m = line.match(/^\[(\d+):(\d+(?:\.\d+)?)\]\s*(.*)$/);
        return m ? { time: Number(m[1]) * 60 + Number(m[2]), text: m[3] || "•••" } : null;
      }).filter(Boolean);
      if (!state.lyrics.length) throw new Error();
      $("lyricsBox").innerHTML = state.lyrics
        .map((l, i) => `<div class="lyric-line" data-idx="${i}">${l.text}</div>`)
        .join("");
      $("lyricsBox").querySelectorAll(".lyric-line").forEach((el) => {
        el.onclick = () => { audio.currentTime = state.lyrics[Number(el.dataset.idx)].time; };
      });
    } catch (_) {
      $("lyricsBox").innerHTML = `<div class="lyric-line active">${track.title}</div><div class="lyric-line near-1">${track.artist}</div>`;
    }
  }

  // Renderers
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
        const item = items[Number(card.dataset.hero)];
        if (item.isPlaceholder) {
          $("extModal").classList.add("open");
        } else {
          state.queue = items;
          playAt(Number(card.dataset.hero));
        }
      };
    });
  }

  function renderQuickGrid(tracks) {
    state.queue = tracks;
    $("quickGrid").innerHTML = tracks.slice(0, 12).map((t, i) => `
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
      </div>
    `).join("");
    $("quickGrid").querySelectorAll(".song-row").forEach((row) => {
      row.onclick = () => {
        const idx = Number(row.dataset.qi);
        if (tracks[idx].isPlaceholder) {
          $("extModal").classList.add("open");
        } else {
          playAt(idx);
        }
      };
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
        const idx = Number(card.dataset.ci);
        if (tracks[idx].isPlaceholder) {
          $("extModal").classList.add("open");
        } else {
          state.queue = tracks;
          playAt(idx);
        }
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

  async function playAt(idx) {
    const track = state.queue[idx];
    if (!track || track.isPlaceholder) return;
    state.index = idx;

    $("miniCover").src = $("sheetArt").src = track.artwork || monoSvg("Z");
    $("miniTitle").textContent = $("sheetTitle").textContent = track.title;
    $("miniArtist").textContent = $("sheetArtist").textContent = track.artist;
    updateMeshFromArt(track.artwork);
    renderQuickGrid(state.queue);
    loadLyrics(track);

    ensureEq();
    if (audioCtx.state === "suspended") await audioCtx.resume();

    const { streamUrl } = await callExt("RESOLVE_STREAM", { videoId: track.videoId });
    audio.src = streamUrl;
    await audio.play();
  }

  async function loadHomeFeed() {
    if (!state.extReady) {
      renderHero(PLACEHOLDER_SEEDS);
      renderQuickGrid(PLACEHOLDER_SEEDS);
      renderCardShelf(PLACEHOLDER_SEEDS);
      return;
    }
    try {
      const seed = CURATED_QUERIES[Math.floor(Math.random() * CURATED_QUERIES.length)];
      $("quickTitle").textContent = "Quick Picks";
      $("quickSub").textContent = "Streaming via YouTube Music";
      const { tracks } = await callExt("SEARCH_YTM", { query: seed });
      if (tracks && tracks.length) {
        renderHero(tracks.slice(0, 3).map((t, i) => ({ ...t, tag: ["Top Pick", "Featured", "Trending"][i] })));
        renderQuickGrid(tracks.slice(0, 12));
        renderCardShelf(tracks.slice(3, 15));
      }
    } catch (e) {
      $("quickSub").textContent = e.message;
    }
  }

  async function runSearch(query) {
    if (!query.trim()) return loadHomeFeed();
    if (!state.extReady) {
      $("extModal").classList.add("open");
      return;
    }
    $("pageHeading").textContent = "Search";
    $("quickTitle").textContent = `Top Results for "${query}"`;
    $("quickSub").textContent = "YouTube Music";
    const { tracks } = await callExt("SEARCH_YTM", { query });
    renderHero((tracks || []).slice(0, 3).map((t) => ({ ...t, tag: "Top Match" })));
    renderQuickGrid(tracks || []);
    renderCardShelf((tracks || []).slice(3));
  }

  // Navigation Views
  document.querySelectorAll("[data-view]").forEach((btn) => {
    btn.onclick = () => {
      document.querySelectorAll(".nav-item").forEach((n) => n.classList.remove("active"));
      btn.classList.add("active");
      state.view = btn.dataset.view;
      if (state.view === "explore") {
        $("pageHeading").textContent = "Explore";
        runSearch("indie dream pop alternative");
      } else {
        $("pageHeading").textContent = "Listen Now";
        loadHomeFeed();
      }
    };
  });

  // Search Inputs
  let timer;
  const onSearchInput = (e) => {
    clearTimeout(timer);
    timer = setTimeout(() => runSearch(e.target.value), 360);
  };
  $("desktopSearch").addEventListener("input", onSearchInput);
  $("mobileSearch").addEventListener("input", onSearchInput);

  // Player Controls & Sheet
  const togglePlay = () => (audio.paused ? audio.play() : audio.pause());
  $("miniPlayBtn").onclick = $("sheetPlayBtn").onclick = (e) => { e.stopPropagation(); togglePlay(); };
  $("miniNextBtn").onclick = $("sheetNextBtn").onclick = (e) => { e.stopPropagation(); if (state.queue.length) playAt((state.index + 1) % state.queue.length); };
  $("miniPrevBtn").onclick = $("sheetPrevBtn").onclick = (e) => { e.stopPropagation(); if (state.queue.length) playAt((state.index - 1 + state.queue.length) % state.queue.length); };

  $("miniBar").onclick = () => $("playerSheet").classList.add("open");
  $("miniLyricsBtn").onclick = (e) => { e.stopPropagation(); $("playerSheet").classList.add("open"); };
  $("closeSheetBtn").onclick = $("sheetCloseIcon").onclick = () => $("playerSheet").classList.remove("open");

  document.querySelectorAll(".panel-tab").forEach((tab) => {
    tab.onclick = () => {
      document.querySelectorAll(".panel-tab").forEach((t) => t.classList.remove("active"));
      tab.classList.add("active");
      const showLyrics = tab.dataset.panel === "lyrics";
      $("lyricsBox").style.display = showLyrics ? "flex" : "none";
      $("queueBox").style.display = showLyrics ? "none" : "flex";
    };
  });

  // Modals & Sliders
  $("openEqBtn").onclick = () => $("eqModal").classList.add("open");
  $("closeEqBtn").onclick = () => $("eqModal").classList.remove("open");
  $("openExtModalBtn").onclick = $("topExtChip").onclick = $("bannerSetupBtn").onclick = () => $("extModal").classList.add("open");
  $("closeExtBtn").onclick = $("doneExtBtn").onclick = () => $("extModal").classList.remove("open");

  $("volSlider").oninput = (e) => { audio.volume = Number(e.target.value); };
  $("speedSlider").oninput = (e) => {
    audio.playbackRate = Number(e.target.value);
    $("speedReadout").textContent = `${audio.playbackRate.toFixed(2)}×`;
  };

  const fmt = (s) => `${Math.floor(s / 60)}:${String(Math.floor(s % 60)).padStart(2, "0")}`;
  audio.addEventListener("play", () => {
    $("miniPlayIcon").innerHTML = $("sheetPlayIcon").innerHTML = PAUSE_SVG;
    $("playerSheet").classList.add("is-playing");
  });
  audio.addEventListener("pause", () => {
    $("miniPlayIcon").innerHTML = $("sheetPlayIcon").innerHTML = PLAY_SVG;
    $("playerSheet").classList.remove("is-playing");
  });
  audio.addEventListener("ended", () => $("sheetNextBtn").click());
  audio.addEventListener("timeupdate", () => {
    if (!audio.duration) return;
    const ratio = audio.currentTime / audio.duration;
    $("scrubber").value = Math.round(ratio * 1000);
    $("miniProgressFill").style.width = `${(ratio * 100).toFixed(2)}%`;
    $("curTime").textContent = fmt(audio.currentTime);
    $("durTime").textContent = fmt(audio.duration);

    if (state.lyrics.length) {
      let activeIdx = 0;
      for (let i = 0; i < state.lyrics.length; i++) {
        if (audio.currentTime >= state.lyrics[i].time) activeIdx = i;
      }
      $("lyricsBox").querySelectorAll(".lyric-line").forEach((el, idx) => {
        const diff = Math.abs(idx - activeIdx);
        el.classList.toggle("active", diff === 0);
        el.classList.toggle("near-1", diff === 1);
        el.classList.toggle("near-2", diff === 2);
        if (diff === 0) el.scrollIntoView({ block: "center", behavior: "smooth" });
      });
    }
  });
  $("scrubber").oninput = (e) => {
    if (audio.duration) audio.currentTime = (Number(e.target.value) / 1000) * audio.duration;
  };

  loadHomeFeed();
})();
