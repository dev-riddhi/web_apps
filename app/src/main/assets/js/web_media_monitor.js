(function() {
  if (window.__webAppsMediaMonitorInstalled) return;
  window.__webAppsMediaMonitorInstalled = true;

  var activeMedia = null;
  var handlers = {};
  var lastReportTime = 0;
  var lastSignature = '';
  var polyfillMetadata = null;
  var currentArtTrackKey = '';
  var currentProbePrimary = '';
  var probeSequenceId = 0;
  var probeInFlight = false;
  var lastProbeAttemptTime = 0;
  var verifiedArtworkTrackKey = '';
  var verifiedArtworkValue = '';
  var pendingTrackNotified = false;
  var pendingTrackTimer = null;
  var loadedArtworkCache = {};
  var loadedArtworkCacheKeys = [];
  var ARTWORK_PROBE_TIMEOUT_MS = 6000;
  var ARTWORK_RETRY_INTERVAL_MS = 2500;
  var PENDING_ARTWORK_WAIT_WITH_CANDIDATES_MS = 1500;
  var ASYNC_ARTWORK_HOST_PATTERNS = [
    'youtube.com',
    'youtu.be',
    'spotify.com',
    'music.apple.com',
    'soundcloud.com',
    'jiosaavn.com',
    'gaana.com',
    'wynk.in',
    'music.amazon.',
    'tidal.com',
    'deezer.com',
    'pandora.com',
    'bandcamp.com',
    'twitch.tv',
    'appassets.androidplatform.net'
  ];

  function siteUsesAsyncArtwork() {
    var host = (location.hostname || '').toLowerCase();
    if (!host) return false;
    for (var i = 0; i < ASYNC_ARTWORK_HOST_PATTERNS.length; i++) {
      if (host.indexOf(ASYNC_ARTWORK_HOST_PATTERNS[i]) !== -1) {
        return true;
      }
    }
    return false;
  }

  function shouldKeepVisible() {
    return !!window.__webAppsKeepBackground;
  }

  function patchVisibilityProperty(target, prop, value) {
    try {
      var desc = Object.getOwnPropertyDescriptor(target, prop);
      var origGet = desc && desc.get;
      Object.defineProperty(target, prop, {
        configurable: true,
        get: function() {
          if (shouldKeepVisible()) return value;
          return origGet ? origGet.call(this) : value;
        }
      });
    } catch (_) {}
  }

  if (typeof Document !== 'undefined' && Document.prototype) {
    patchVisibilityProperty(Document.prototype, 'hidden', false);
    patchVisibilityProperty(Document.prototype, 'visibilityState', 'visible');
    patchVisibilityProperty(Document.prototype, 'webkitHidden', false);
    patchVisibilityProperty(Document.prototype, 'webkitVisibilityState', 'visible');
  }

  var blockedEvents = ['visibilitychange', 'webkitvisibilitychange', 'pagehide', 'freeze'];
  for (var i = 0; i < blockedEvents.length; i++) {
    (function(evtName) {
      document.addEventListener(evtName, function(e) {
        if (shouldKeepVisible()) {
          e.stopImmediatePropagation();
        }
      }, true);
      window.addEventListener(evtName, function(e) {
        if (shouldKeepVisible()) {
          e.stopImmediatePropagation();
        }
      }, true);
    })(blockedEvents[i]);
  }

  if (typeof window.MediaMetadata === 'undefined') {
    window.MediaMetadata = function(init) {
      init = init || {};
      this.title = init.title || '';
      this.artist = init.artist || '';
      this.album = init.album || '';
      this.artwork = Array.isArray(init.artwork) ? init.artwork.slice() : [];
    };
  }

  if (!navigator.mediaSession) {
    var polyfillSession = {
      _metadata: null,
      playbackState: 'none',
      setActionHandler: function(action, handler) {
        if (handler) {
          handlers[action] = handler;
        } else {
          delete handlers[action];
        }
      },
      setPositionState: function() {}
    };
    Object.defineProperty(polyfillSession, 'metadata', {
      configurable: true,
      enumerable: true,
      get: function() { return this._metadata; },
      set: function(val) {
        this._metadata = val || null;
        polyfillMetadata = this._metadata;
        setTimeout(function() { report(true); }, 0);
      }
    });
    try {
      Object.defineProperty(navigator, 'mediaSession', {
        configurable: true,
        enumerable: true,
        get: function() { return polyfillSession; }
      });
    } catch (_) {
      try { navigator.mediaSession = polyfillSession; } catch (__) {}
    }
  } else {
    try {
      var msProto = Object.getPrototypeOf(navigator.mediaSession);
      var metaDesc = (msProto && Object.getOwnPropertyDescriptor(msProto, 'metadata')) ||
                     Object.getOwnPropertyDescriptor(navigator.mediaSession, 'metadata');
      if (metaDesc && metaDesc.set && metaDesc.get) {
        Object.defineProperty(navigator.mediaSession, 'metadata', {
          configurable: true,
          enumerable: true,
          get: function() { return metaDesc.get.call(this); },
          set: function(val) {
            polyfillMetadata = val || null;
            metaDesc.set.call(this, val);
            setTimeout(function() { report(true); }, 0);
          }
        });
      }
    } catch (_) {}
    if (navigator.mediaSession.setActionHandler) {
      var origSetHandler = navigator.mediaSession.setActionHandler.bind(navigator.mediaSession);
      navigator.mediaSession.setActionHandler = function(action, handler) {
        handlers[action] = handler;
        return origSetHandler(action, handler);
      };
    }
  }

  function firstText(selectors) {
    for (var i = 0; i < selectors.length; i++) {
      var node = document.querySelector(selectors[i]);
      if (node && node.textContent) {
        var txt = node.textContent.trim();
        if (txt) return txt;
      }
    }
    return '';
  }

  function metaContent(selectors) {
    for (var i = 0; i < selectors.length; i++) {
      var node = document.querySelector(selectors[i]);
      var content = node && node.getAttribute('content');
      if (content && content.trim()) return content.trim();
    }
    return '';
  }

  function resolveUrl(raw) {
    if (!raw) return '';
    try {
      return new URL(raw, location.href).href;
    } catch (_) {
      return '';
    }
  }

  function collectArtworkCandidates(meta, el) {
    var candidates = [];
    function addCandidate(raw) {
      var resolved = resolveUrl(raw);
      if (!resolved) return;
      if (resolved.indexOf('data:image/gif') === 0) return;
      if (candidates.indexOf(resolved) === -1) {
        candidates.push(resolved);
      }
    }

    if (meta && meta.artwork && meta.artwork.length > 0) {
      var scored = [];
      for (var i = 0; i < meta.artwork.length; i++) {
        var art = meta.artwork[i];
        if (!art || !art.src) continue;
        var score = 0;
        if (art.sizes) {
          var m = String(art.sizes).match(/(\d+)/);
          if (m) score = parseInt(m[1], 10) || 0;
        }
        scored.push({ src: art.src, score: score });
      }
      scored.sort(function(a, b) { return b.score - a.score; });
      for (var s = 0; s < scored.length; s++) {
        addCandidate(scored[s].src);
      }
    }
    if (location.hostname.indexOf('youtube.com') !== -1) {
      try {
        var vid = '';
        var player = document.querySelector('#movie_player, .html5-video-player');
        if (player && typeof player.getVideoData === 'function') {
          var vdata = player.getVideoData();
          if (vdata && vdata.video_id) vid = String(vdata.video_id);
        }
        if (!vid) {
          var params = new URLSearchParams(location.search);
          vid = params.get('v') || '';
        }
        if (!vid && location.pathname.indexOf('/shorts/') === 0) {
          vid = location.pathname.split('/shorts/')[1].split('/')[0];
        }
        if (vid) {
          addCandidate('https://i.ytimg.com/vi/' + vid + '/hqdefault.jpg');
          addCandidate('https://i.ytimg.com/vi/' + vid + '/mqdefault.jpg');
        }
        var ytImgs = document.querySelectorAll(
          'ytmusic-player-bar img.image, ytmusic-player-bar img, .ytmusic-player-bar img, ' +
          '#song-image img, ytmusic-player-page #thumbnail img, ytm-player-bar img, .player-bar img'
        );
        for (var y = 0; y < ytImgs.length; y++) {
          if (ytImgs[y] && ytImgs[y].src) {
            addCandidate(ytImgs[y].src);
          }
        }
      } catch (_) {}
    }
    if (el && el.poster) {
      addCandidate(el.poster);
    }
    addCandidate(metaContent(['meta[property="og:image"]', 'meta[name="twitter:image"]']));
    return candidates;
  }

  function imageToDataUrl(img) {
    var canvas = null;
    try {
      var w = img.naturalWidth || 0;
      var h = img.naturalHeight || 0;
      if (w <= 1 || h <= 1) return '';
      var maxSide = Math.max(w, h);
      var scale = maxSide > 256 ? (256 / maxSide) : 1;
      var cw = Math.max(1, Math.round(w * scale));
      var ch = Math.max(1, Math.round(h * scale));
      canvas = document.createElement('canvas');
      canvas.width = cw;
      canvas.height = ch;
      var ctx = canvas.getContext('2d');
      if (!ctx) return '';
      ctx.drawImage(img, 0, 0, cw, ch);
      return canvas.toDataURL('image/jpeg', 0.88);
    } catch (_) {
      return '';
    } finally {
      if (canvas) {
        canvas.width = 0;
        canvas.height = 0;
      }
    }
  }

  function checkImageUrlInJs(url, allowCors, onResult) {
    try {
      var img = new Image();
      var settled = false;
      var timer = setTimeout(function() {
        if (settled) return;
        settled = true;
        img.onload = null;
        img.onerror = null;
        img.src = '';
        if (allowCors) {
          checkImageUrlInJs(url, false, onResult);
        } else {
          onResult(false, '');
        }
      }, ARTWORK_PROBE_TIMEOUT_MS);

      function finish(ok, value) {
        if (settled) return;
        settled = true;
        clearTimeout(timer);
        img.onload = null;
        img.onerror = null;
        img.src = '';
        onResult(ok, value);
      }

      if (allowCors) {
        img.crossOrigin = 'anonymous';
      }
      img.onload = function() {
        if (img.naturalWidth > 1 && img.naturalHeight > 1) {
          var dataUrl = (allowCors || url.indexOf('blob:') === 0) ? imageToDataUrl(img) : '';
          finish(true, dataUrl || url);
        } else {
          finish(false, '');
        }
      };
      img.onerror = function() {
        if (settled) return;
        settled = true;
        clearTimeout(timer);
        img.onload = null;
        img.onerror = null;
        img.src = '';
        if (allowCors) {
          checkImageUrlInJs(url, false, onResult);
        } else {
          onResult(false, '');
        }
      };
      img.src = url;
    } catch (_) {
      onResult(false, '');
    }
  }

  function readTrackSnapshot() {
    var el = findActiveMedia();
    if (!el) return null;
    var meta = (navigator.mediaSession && navigator.mediaSession.metadata) || polyfillMetadata || null;
    var title = (meta && meta.title) ||
      firstText([
        'ytmusic-player-bar .title',
        'ytmusic-player-bar yt-formatted-string.title',
        'ytm-player-bar .title',
        '.player-bar .title',
        '.song-title',
        'ytmusic-player-page .title',
        'ytd-watch-metadata #title h1 yt-formatted-string',
        '.slim-video-information-title',
        'h2.slim-video-information-title',
        '.ytm-slim-video-information-title'
      ]) ||
      metaContent(['meta[property="og:title"]', 'meta[name="title"]']) ||
      document.title || '';

    var artist = (meta && meta.artist) ||
      firstText([
        'ytmusic-player-bar .byline',
        'ytmusic-player-bar .subtitle',
        'ytm-player-bar .byline',
        'ytm-player-bar .subtitle',
        '.player-bar .byline',
        '.player-bar .subtitle',
        'ytmusic-player-page .byline',
        'ytd-watch-metadata ytd-channel-name #text a',
        '.slim-owner-icon-and-title .ytm-owner-name',
        'ytm-slim-owner-renderer .ytm-owner-name',
        '.slim-owner-channel-name'
      ]) ||
      metaContent(['meta[name="author"]']) || '';

    var album = (meta && meta.album) ||
      metaContent(['meta[property="og:site_name"]']) || '';

    return {
      el: el,
      meta: meta,
      title: String(title),
      artist: String(artist),
      album: String(album),
      trackKey: String(title) + '|' + String(artist),
      posMs: isFinite(el.currentTime) ? Math.floor(el.currentTime * 1000) : 0,
      durMs: (isFinite(el.duration) && el.duration > 0) ? Math.floor(el.duration * 1000) : 0,
      isPlaying: !el.paused && !el.ended
    };
  }

  function cacheLoadedArtwork(sourceUrl, readyValue) {
    if (!sourceUrl || !readyValue) return;
    if (!loadedArtworkCache[sourceUrl]) {
      loadedArtworkCacheKeys.push(sourceUrl);
      if (loadedArtworkCacheKeys.length > 10) {
        var oldestKey = loadedArtworkCacheKeys.shift();
        if (oldestKey) delete loadedArtworkCache[oldestKey];
      }
    }
    loadedArtworkCache[sourceUrl] = readyValue;
  }

  function findImmediateArtworkValue(candidates) {
    if (!candidates || candidates.length === 0) return '';
    for (var i = 0; i < candidates.length; i++) {
      var url = candidates[i];
      if (!url) continue;
      if (url.indexOf('data:image/') === 0) {
        return url;
      }
      if (loadedArtworkCache[url]) {
        return loadedArtworkCache[url];
      }
    }
    return '';
  }

  function clearPendingTrackTimer() {
    if (pendingTrackTimer) {
      clearTimeout(pendingTrackTimer);
      pendingTrackTimer = null;
    }
  }

  function dispatchSnapshotToKotlin(snap, force) {
    if (!snap) return;
    var artworkValue = (verifiedArtworkTrackKey === snap.trackKey) ? verifiedArtworkValue : '';
    var sig = [snap.isPlaying, snap.title, snap.artist, snap.album, artworkValue, snap.durMs].join('|');
    if (!force && sig === lastSignature && !snap.isPlaying) return;
    lastSignature = sig;
    pendingTrackNotified = true;
    clearPendingTrackTimer();
    try {
      AndroidMediaBridge.onMediaUpdate(
        snap.isPlaying,
        snap.title,
        snap.artist,
        snap.album,
        String(artworkValue),
        snap.posMs,
        snap.durMs
      );
    } catch (_) {}
  }

  function probeAndNotifyArtwork(trackKey, title, artist, candidates) {
    if (!candidates || candidates.length === 0) return;

    var primaryCandidate = candidates[0] || '';
    if (verifiedArtworkTrackKey === trackKey && verifiedArtworkValue) {
      return;
    }

    var now = Date.now();
    if (currentArtTrackKey === trackKey && probeInFlight && currentProbePrimary === primaryCandidate) {
      return;
    }
    if (currentArtTrackKey === trackKey &&
        currentProbePrimary === primaryCandidate &&
        (now - lastProbeAttemptTime) < ARTWORK_RETRY_INTERVAL_MS) {
      return;
    }

    currentProbePrimary = primaryCandidate;
    lastProbeAttemptTime = now;
    probeInFlight = true;
    var mySeq = ++probeSequenceId;

    function finishWithArtwork(sourceUrl, readyValue) {
      if (mySeq !== probeSequenceId || currentArtTrackKey !== trackKey) return;
      probeInFlight = false;
      cacheLoadedArtwork(sourceUrl, readyValue);
      verifiedArtworkTrackKey = trackKey;
      verifiedArtworkValue = readyValue;
      clearPendingTrackTimer();
      if (!pendingTrackNotified) {
        var latest = readTrackSnapshot();
        if (latest && latest.trackKey === trackKey) {
          dispatchSnapshotToKotlin(latest, true);
          return;
        }
      }
      try {
        AndroidMediaBridge.onArtworkReady(String(title), String(artist), String(readyValue));
      } catch (_) {}
    }

    function tryIndex(idx) {
      if (mySeq !== probeSequenceId || idx >= candidates.length) {
        if (mySeq === probeSequenceId) {
          probeInFlight = false;
        }
        return;
      }
      var url = candidates[idx];
      if (url.indexOf('data:image/') === 0) {
        finishWithArtwork(url, url);
        return;
      }
      if (loadedArtworkCache[url]) {
        finishWithArtwork(url, loadedArtworkCache[url]);
        return;
      }
      checkImageUrlInJs(url, true, function(ok, readyValue) {
        if (mySeq !== probeSequenceId) return;
        if (ok && readyValue) {
          finishWithArtwork(url, readyValue);
        } else {
          tryIndex(idx + 1);
        }
      });
    }

    tryIndex(0);
  }

  function findActiveMedia() {
    if (activeMedia && document.contains(activeMedia)) {
      return activeMedia;
    }
    var list = document.querySelectorAll('video, audio');
    for (var i = 0; i < list.length; i++) {
      if (!list[i].paused && !list[i].ended) {
        activeMedia = list[i];
        return activeMedia;
      }
    }
    if (list.length > 0) {
      activeMedia = list[0];
      return activeMedia;
    }
    return null;
  }

  function report(force) {
    var now = Date.now();
    if (!force && now - lastReportTime < 1000) return;

    var snap = readTrackSnapshot();
    if (!snap) return;

    lastReportTime = now;
    var candidates = collectArtworkCandidates(snap.meta, snap.el);

    if (snap.trackKey !== currentArtTrackKey) {
      currentArtTrackKey = snap.trackKey;
      currentProbePrimary = '';
      lastProbeAttemptTime = 0;
      probeInFlight = false;
      verifiedArtworkTrackKey = '';
      verifiedArtworkValue = '';
      pendingTrackNotified = false;
      probeSequenceId++;
      clearPendingTrackTimer();

      var immediateArtwork = findImmediateArtworkValue(candidates);
      if (immediateArtwork) {
        verifiedArtworkTrackKey = snap.trackKey;
        verifiedArtworkValue = immediateArtwork;
        dispatchSnapshotToKotlin(snap, true);
        return;
      }

      if (!siteUsesAsyncArtwork()) {
        pendingTrackTimer = setTimeout(function() {
          pendingTrackTimer = null;
          if (!pendingTrackNotified && currentArtTrackKey === snap.trackKey) {
            var latest = readTrackSnapshot();
            if (latest && latest.trackKey === snap.trackKey) {
              dispatchSnapshotToKotlin(latest, true);
            }
          }
        }, PENDING_ARTWORK_WAIT_WITH_CANDIDATES_MS);
      }
      probeAndNotifyArtwork(snap.trackKey, snap.title, snap.artist, candidates);
      return;
    }

    if (!verifiedArtworkValue) {
      var lateImmediate = findImmediateArtworkValue(candidates);
      if (lateImmediate) {
        verifiedArtworkTrackKey = snap.trackKey;
        verifiedArtworkValue = lateImmediate;
        dispatchSnapshotToKotlin(snap, true);
        return;
      }
      probeAndNotifyArtwork(snap.trackKey, snap.title, snap.artist, candidates);
    }

    if (!pendingTrackNotified) {
      return;
    }

    dispatchSnapshotToKotlin(snap, force);
  }

  document.addEventListener('play', function(e) {
    if (e && e.target && (e.target.tagName === 'VIDEO' || e.target.tagName === 'AUDIO')) {
      activeMedia = e.target;
      report(true);
    }
  }, true);

  document.addEventListener('playing', function(e) {
    if (e && e.target && (e.target.tagName === 'VIDEO' || e.target.tagName === 'AUDIO')) {
      activeMedia = e.target;
      report(true);
    }
  }, true);

  document.addEventListener('pause', function(e) {
    if (e && e.target && (e.target.tagName === 'VIDEO' || e.target.tagName === 'AUDIO')) {
      activeMedia = e.target;
      pendingTrackNotified = true;
      clearPendingTrackTimer();
      report(true);
    }
  }, true);

  document.addEventListener('loadedmetadata', function(e) {
    if (e && e.target && (e.target.tagName === 'VIDEO' || e.target.tagName === 'AUDIO')) {
      activeMedia = e.target;
      report(true);
    }
  }, true);

  document.addEventListener('durationchange', function(e) {
    if (e && e.target && e.target === activeMedia) {
      report(true);
    }
  }, true);

  document.addEventListener('timeupdate', function(e) {
    if (e && e.target && e.target === activeMedia && !e.target.paused) {
      report(false);
    }
  }, true);

  document.addEventListener('ended', function(e) {
    if (e && e.target === activeMedia) {
      pendingTrackNotified = true;
      clearPendingTrackTimer();
      report(true);
    }
  }, true);

  if (typeof MutationObserver !== 'undefined') {
    var observeTitle = function() {
      var titleEl = document.querySelector('title');
      if (!titleEl) return;
      new MutationObserver(function() {
        if (activeMedia) report(true);
      }).observe(titleEl, { childList: true, characterData: true, subtree: true });
    };
    if (document.readyState === 'loading') {
      document.addEventListener('DOMContentLoaded', observeTitle, { once: true });
    } else {
      observeTitle();
    }
  }

  window.__webAppsMediaControl = function(action, value) {
    var el = findActiveMedia();
    if (action === 'play') {
      if (handlers.play) {
        try { handlers.play({ action: 'play' }); } catch (_) {}
      } else if (el) {
        el.play().catch(function() {});
      }
    } else if (action === 'pause') {
      if (handlers.pause) {
        try { handlers.pause({ action: 'pause' }); } catch (_) {}
      } else if (el) {
        el.pause();
      }
    } else if (action === 'toggle') {
      if (el && !el.paused) {
        window.__webAppsMediaControl('pause', 0);
      } else {
        window.__webAppsMediaControl('play', 0);
      }
    } else if (action === 'next') {
      if (handlers.nexttrack) {
        try { handlers.nexttrack({ action: 'nexttrack' }); } catch (_) {}
      } else {
        var nextBtn = document.querySelector('.ytp-next-button, [aria-label*="Next" i], [data-testid="control-button-skip-forward"]');
        if (nextBtn) {
          nextBtn.click();
        } else if (el && isFinite(el.currentTime)) {
          el.currentTime = el.currentTime + 15;
        }
      }
    } else if (action === 'previous') {
      if (handlers.previoustrack) {
        try { handlers.previoustrack({ action: 'previoustrack' }); } catch (_) {}
      } else {
        var prevBtn = document.querySelector('.ytp-prev-button, [aria-label*="Previous" i], [data-testid="control-button-skip-back"]');
        if (prevBtn) {
          prevBtn.click();
        } else if (el && isFinite(el.currentTime)) {
          el.currentTime = Math.max(0, el.currentTime - 15);
        }
      }
    } else if (action === 'seek') {
      if (el && isFinite(value)) {
        el.currentTime = Math.max(0, value / 1000);
      }
    }
    setTimeout(function() { report(true); }, 150);
  };
})();
