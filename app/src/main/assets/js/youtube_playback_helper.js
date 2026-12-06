(function() {
  if (!/(^|\.)youtube\.com$/i.test(location.hostname)) return;
  if (window.__webAppsYtOptInstalled) return;
  window.__webAppsYtOptInstalled = true;

  window.__webAppsYtIsBackgrounded = false;
  var lastQualitiesJson = '';
  var lastAudioSummary = '';

  var QUALITY_ORDER = {
    tiny: 1,
    small: 2,
    medium: 3,
    large: 4,
    hd720: 5,
    hd1080: 6,
    hd1440: 7,
    hd2160: 8,
    highres: 9
  };

  var QUALITY_LABELS = {
    tiny: '144p',
    small: '240p',
    medium: '360p',
    large: '480p',
    hd720: '720p',
    hd1080: '1080p',
    hd1440: '1440p',
    hd2160: '2160p',
    highres: '4K+'
  };

  function readAvailableQualities(player) {
    if (!player) return [];
    var map = {};
    try {
      if (typeof player.getAvailableQualityData === 'function') {
        var data = player.getAvailableQualityData() || [];
        for (var i = 0; i < data.length; i++) {
          var item = data[i];
          if (!item || !item.quality || item.quality === 'auto') continue;
          var lbl = item.qualityLabel || QUALITY_LABELS[item.quality] || item.quality;
          map[item.quality] = { value: item.quality, label: String(lbl) };
        }
      }
    } catch (_) {}

    if (Object.keys(map).length === 0) {
      try {
        if (typeof player.getAvailableQualityLevels === 'function') {
          var levels = player.getAvailableQualityLevels() || [];
          for (var j = 0; j < levels.length; j++) {
            var q = levels[j];
            if (!q || q === 'auto') continue;
            map[q] = { value: q, label: QUALITY_LABELS[q] || q };
          }
        }
      } catch (_) {}
    }

    var list = Object.keys(map).map(function(k) { return map[k]; });
    list.sort(function(a, b) {
      var oa = QUALITY_ORDER[a.value] || 99;
      var ob = QUALITY_ORDER[b.value] || 99;
      return oa - ob;
    });
    return list;
  }

  function parseCodecLabel(mimeType) {
    if (!mimeType) return '';
    var lower = String(mimeType).toLowerCase();
    if (lower.indexOf('opus') !== -1) return 'Opus';
    if (lower.indexOf('mp4a') !== -1) return 'AAC';
    if (lower.indexOf('ec-3') !== -1 || lower.indexOf('ac-3') !== -1) return 'Dolby';
    if (lower.indexOf('webm') !== -1) return 'WebM';
    if (lower.indexOf('mp4') !== -1) return 'MP4';
    return '';
  }

  function parseAudioQualityLabel(raw) {
    if (!raw) return '';
    var upper = String(raw).toUpperCase();
    if (upper.indexOf('HIGH') !== -1) return 'High';
    if (upper.indexOf('MEDIUM') !== -1) return 'Medium';
    if (upper.indexOf('LOW') !== -1) return 'Low';
    return '';
  }

  function readAudioStreamSummary(player) {
    if (!player) return '';
    try {
      var stats = typeof player.getVideoStats === 'function' ? player.getVideoStats() : null;
      var afmt = stats && stats.afmt ? String(stats.afmt).trim() : '';
      var resp = (typeof player.getPlayerResponse === 'function' ? player.getPlayerResponse() : null) ||
        window.ytInitialPlayerResponse || null;
      var formats = resp && resp.streamingData && Array.isArray(resp.streamingData.adaptiveFormats)
        ? resp.streamingData.adaptiveFormats : null;
      var matched = null;
      if (formats && afmt) {
        for (var i = 0; i < formats.length; i++) {
          var f = formats[i];
          if (f && String(f.itag) === afmt) {
            matched = f;
            break;
          }
        }
      }
      if (matched) {
        var parts = [];
        var codec = parseCodecLabel(matched.mimeType);
        if (codec) parts.push(codec);
        var bps = matched.averageBitrate || matched.bitrate || 0;
        if (bps > 0) parts.push(Math.round(bps / 1000) + ' kbps');
        var qLabel = parseAudioQualityLabel(matched.audioQuality);
        if (qLabel) parts.push(qLabel);
        if (parts.length > 0) return parts.join(' \u2022 ');
      }
      if (afmt) return 'itag ' + afmt;
    } catch (_) {}
    return '';
  }

  function reportAvailableQualities() {
    var player = document.querySelector('#movie_player, .html5-video-player');
    var list = readAvailableQualities(player);
    var json = JSON.stringify(list);
    if (json !== lastQualitiesJson) {
      lastQualitiesJson = json;
      try {
        if (window.AndroidYtPlaybackBridge && window.AndroidYtPlaybackBridge.onAvailableQualities) {
          window.AndroidYtPlaybackBridge.onAvailableQualities(json);
        }
      } catch (_) {}
    }
    var audioSummary = readAudioStreamSummary(player);
    if (audioSummary !== lastAudioSummary) {
      lastAudioSummary = audioSummary;
      try {
        if (window.AndroidYtPlaybackBridge && window.AndroidYtPlaybackBridge.onAudioStreamInfo) {
          window.AndroidYtPlaybackBridge.onAudioStreamInfo(audioSummary);
        }
      } catch (_) {}
    }
    return { player: player, list: list };
  }

  function applyQualityCap() {
    var info = reportAvailableQualities();
    var player = info.player;
    var list = info.list;
    var q = window.__webAppsYtForceQuality;
    if (!q || q === 'off' || !player) return;

    if (list.length > 0) {
      var found = false;
      for (var i = 0; i < list.length; i++) {
        if (list[i].value === q) {
          found = true;
          break;
        }
      }
      if (!found) {
        q = list[0].value;
      }
    }

    try {
      if (typeof player.setPlaybackQualityRange === 'function') {
        player.setPlaybackQualityRange(q, q);
      }
      if (typeof player.setPlaybackQuality === 'function') {
        player.setPlaybackQuality(q);
      }
    } catch (_) {}
  }

  function applyVideoVisibility() {
    var shouldHide = !!window.__webAppsYtForceHideVideo ||
      (!!window.__webAppsYtIsBackgrounded && !!window.__webAppsYtHideVideoInBg);
    var videos = document.querySelectorAll('video');
    for (var i = 0; i < videos.length; i++) {
      if (shouldHide) {
        videos[i].style.setProperty('visibility', 'hidden', 'important');
      } else {
        videos[i].style.removeProperty('visibility');
      }
    }
  }

  window.__webAppsSetYtBackgrounded = function(isBackgrounded) {
    window.__webAppsYtIsBackgrounded = !!isBackgrounded;
    applyVideoVisibility();
  };

  window.__webAppsReportYtQualities = function() {
    lastQualitiesJson = '';
    lastAudioSummary = '';
    reportAvailableQualities();
  };

  window.__webAppsApplyYtOptions = function() {
    applyQualityCap();
    applyVideoVisibility();
  };

  document.addEventListener('play', function(e) {
    if (e && e.target && e.target.tagName === 'VIDEO') {
      applyQualityCap();
      applyVideoVisibility();
    }
  }, true);

  document.addEventListener('loadedmetadata', function(e) {
    if (e && e.target && e.target.tagName === 'VIDEO') {
      applyQualityCap();
      applyVideoVisibility();
    }
  }, true);

  document.addEventListener('playing', function(e) {
    if (e && e.target && e.target.tagName === 'VIDEO') {
      applyQualityCap();
      applyVideoVisibility();
    }
  }, true);
})();
