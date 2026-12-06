(function() {
  if (window.__webAppsThemeObserverInstalled) return;
  window.__webAppsThemeObserverInstalled = true;

  var lastSent = null;

  function parseRgb(color) {
    if (!color) return null;
    var c = color.trim().toLowerCase();
    if (!c || c === 'transparent' || c === 'none' || c === 'inherit') return null;
    if (c.indexOf('rgb') === 0) {
      var inner = c.slice(c.indexOf('(') + 1, c.lastIndexOf(')'));
      var parts = inner.split(/[,\s/]+/).filter(Boolean);
      if (parts.length < 3) return null;
      var r = parseFloat(parts[0]);
      var g = parseFloat(parts[1]);
      var b = parseFloat(parts[2]);
      var a = parts.length >= 4 ? parseFloat(parts[3]) : 1;
      if (isNaN(r) || isNaN(g) || isNaN(b) || isNaN(a) || a <= 0.05) return null;
      return { r: r, g: g, b: b, a: Math.min(1, Math.max(0, a)) };
    }
    return null;
  }

  function blendOverBase(fgColor, baseRgb) {
    var fg = parseRgb(fgColor);
    if (!fg) return null;
    if (fg.a >= 0.96 || !baseRgb) {
      return 'rgb(' + Math.round(fg.r) + ',' + Math.round(fg.g) + ',' + Math.round(fg.b) + ')';
    }
    var r = Math.round(fg.r * fg.a + baseRgb.r * (1 - fg.a));
    var g = Math.round(fg.g * fg.a + baseRgb.g * (1 - fg.a));
    var b = Math.round(fg.b * fg.a + baseRgb.b * (1 - fg.a));
    return 'rgb(' + r + ',' + g + ',' + b + ')';
  }

  function resolveBaseRgb() {
    var candidates = [document.body, document.documentElement];
    for (var i = 0; i < candidates.length; i++) {
      if (!candidates[i]) continue;
      var rgb = parseRgb(window.getComputedStyle(candidates[i]).backgroundColor);
      if (rgb && rgb.a >= 0.5) {
        return rgb;
      }
    }
    return null;
  }

  function matchesHeaderShape(el) {
    if (!el || !el.getBoundingClientRect || !window.innerWidth) return false;
    var rect = el.getBoundingClientRect();
    return rect.width >= window.innerWidth * 0.6 &&
      rect.top <= 28 &&
      rect.bottom >= 8 &&
      rect.height >= 24 &&
      rect.height <= 240;
  }

  function sampleTopSurfaceColor(baseRgb) {
    if (!document.elementFromPoint || !window.innerWidth) return '';
    var xs = [
      Math.floor(window.innerWidth * 0.5),
      Math.min(24, Math.floor(window.innerWidth * 0.2)),
      Math.max(window.innerWidth - 24, Math.floor(window.innerWidth * 0.8))
    ];
    var ys = [6, 18];
    for (var yi = 0; yi < ys.length; yi++) {
      for (var xi = 0; xi < xs.length; xi++) {
        var el = document.elementFromPoint(xs[xi], ys[yi]);
        while (el && el !== document.documentElement) {
          if (matchesHeaderShape(el)) {
            var bg = window.getComputedStyle(el).backgroundColor;
            var rgb = parseRgb(bg);
            if (rgb && rgb.a >= 0.45) {
              return blendOverBase(bg, baseRgb) || bg;
            }
          }
          el = el.parentElement;
        }
      }
    }

    var headerNodes = document.querySelectorAll('header, [role="banner"], nav');
    for (var h = 0; h < headerNodes.length && h < 8; h++) {
      var node = headerNodes[h];
      if (!matchesHeaderShape(node)) continue;
      var headerBg = window.getComputedStyle(node).backgroundColor;
      var headerRgb = parseRgb(headerBg);
      if (headerRgb && headerRgb.a >= 0.45) {
        return blendOverBase(headerBg, baseRgb) || headerBg;
      }
    }
    return '';
  }

  function readMetaThemeColor() {
    var metas = document.querySelectorAll('meta[name="theme-color"], meta[name="msapplication-TileColor"]');
    for (var i = 0; i < metas.length; i++) {
      var media = metas[i].getAttribute('media');
      if (media && window.matchMedia && !window.matchMedia(media).matches) {
        continue;
      }
      var content = metas[i].getAttribute('content');
      if (content && content.trim() && content.trim().toLowerCase() !== 'transparent') {
        return content.trim();
      }
    }
    return '';
  }

  function detectColor() {
    var baseRgb = resolveBaseRgb();
    var topBg = sampleTopSurfaceColor(baseRgb);
    if (topBg) return topBg;

    var metaColor = readMetaThemeColor();
    if (metaColor) return metaColor;

    if (document.body) {
      var bodyBg = window.getComputedStyle(document.body).backgroundColor;
      var bodyParsed = parseRgb(bodyBg);
      if (bodyParsed && bodyParsed.a >= 0.45) return bodyBg;
    }
    if (document.documentElement) {
      var rootBg = window.getComputedStyle(document.documentElement).backgroundColor;
      var rootParsed = parseRgb(rootBg);
      if (rootParsed && rootParsed.a >= 0.45) return rootBg;
    }
    return '';
  }

  window.__webAppsReportThemeColor = function() {
    if (document.hidden) return;
    var color = detectColor();
    if (color !== lastSent) {
      lastSent = color;
      try {
        AndroidThemeBridge.onThemeColor(color);
      } catch (_) {}
    }
  };

  function scheduleDelayedChecks() {
    window.__webAppsReportThemeColor();
    setTimeout(window.__webAppsReportThemeColor, 250);
    setTimeout(window.__webAppsReportThemeColor, 850);
  }

  function attachObservers() {
    scheduleDelayedChecks();
    if (typeof MutationObserver === 'undefined') return;
    var scheduled = false;
    var schedule = function() {
      if (scheduled || document.hidden) return;
      scheduled = true;
      setTimeout(function() {
        scheduled = false;
        window.__webAppsReportThemeColor();
      }, 140);
    };
    if (document.head) {
      new MutationObserver(schedule).observe(document.head, {
        childList: true,
        subtree: true,
        attributes: true,
        attributeFilter: ['content', 'media']
      });
    }
    if (document.documentElement) {
      new MutationObserver(schedule).observe(document.documentElement, {
        attributes: true,
        attributeFilter: ['style', 'class', 'dark', 'theme', 'data-theme', 'data-color-mode']
      });
    }
    if (document.body) {
      new MutationObserver(schedule).observe(document.body, {
        attributes: true,
        attributeFilter: ['style', 'class', 'dark', 'theme', 'data-theme']
      });
    }
  }

  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', attachObservers, { once: true });
  } else {
    attachObservers();
  }
  window.addEventListener('load', scheduleDelayedChecks);
  window.addEventListener('pageshow', scheduleDelayedChecks);
  window.addEventListener('popstate', scheduleDelayedChecks);
  window.addEventListener('hashchange', scheduleDelayedChecks);
  window.addEventListener('yt-navigate-finish', scheduleDelayedChecks);
})();
