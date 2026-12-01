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
    autoplay: savedPrefs.autoplay !== false
  };

  function applySettings() {
    document.documentElement.style.setProperty("--glass-blur", settings.reducedBlur ? "8px" : "26px");
    $("meshBg").classList.toggle("off", !settings.ambientMesh);
    $("settingQuality").value = settings.quality;
    $("settingReducedBlur").checked = settings.reducedBlur;
    $("settingAmbientMesh").checked = settings.ambientMesh;
    $("settingAutoplay").checked = settings.autoplay;
    localStorage.setItem("zen_web_settings", JSON.stringify(settings));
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
      row.onclick = () => playAt(Number(row.dataset.qi));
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
    updateMeshFromArt(track.artwork);
    renderQuickGrid(state.queue);

    ensureEq();
    if (audioCtx.state === "suspended") await audioCtx.resume();

    const { streamUrl } = await callExt("RESOLVE_STREAM", {
      videoId: track.videoId,
      quality: settings.quality
    });
    audio.src = streamUrl;
    await audio.play();
  }

  // Multi-artist parallel fetch + deduplication + Fisher-Yates shuffle
  async function loadHomeFeed() {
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

  document.querySelectorAll("[data-view]").forEach((btn) => {
    btn.onclick = () => {
      document.querySelectorAll(".nav-item").forEach((n) => n.classList.remove("active"));
      btn.classList.add("active");
      state.view = btn.dataset.view;
      if (state.view === "explore") {
        $("pageHeading").textContent = "Explore";
        loadHomeFeed();
      } else {
        $("pageHeading").textContent = "Listen Now";
        loadHomeFeed();
      }
    };
  });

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

  // Modals & Settings Listeners
  $("openEqBtn").onclick = () => $("eqModal").classList.add("open");
  $("closeEqBtn").onclick = () => $("eqModal").classList.remove("open");
  $("openExtModalBtn").onclick = $("topExtChip").onclick = $("bannerSetupBtn").onclick = () => $("extModal").classList.add("open");
  $("closeExtBtn").onclick = $("doneExtBtn").onclick = () => $("extModal").classList.remove("open");

  $("sidebarSettingsBtn").onclick = $("topSettingsBtn").onclick = $("mobileSettingsBtn").onclick = () => $("settingsModal").classList.add("open");
  $("closeSettingsBtn").onclick = $("doneSettingsBtn").onclick = () => $("settingsModal").classList.remove("open");

  $("settingQuality").onchange = (e) => { settings.quality = e.target.value; applySettings(); };
  $("settingReducedBlur").onchange = (e) => { settings.reducedBlur = e.target.checked; applySettings(); };
  $("settingAmbientMesh").onchange = (e) => { settings.ambientMesh = e.target.checked; applySettings(); };
  $("settingAutoplay").onchange = (e) => { settings.autoplay = e.target.checked; applySettings(); };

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
  });
  $("scrubber").oninput = (e) => {
    if (audio.duration) audio.currentTime = (Number(e.target.value) / 1000) * audio.duration;
  };

  applySettings();
  loadHomeFeed();
})();
