(function(nav) {
  if (!nav) return false;
  var targetOrigin = nav.origin;
  var targetPath = nav.path;
  if (!targetOrigin || location.origin.toLowerCase() !== targetOrigin) {
    return false;
  }
  if (location.pathname === targetPath && !location.search && !location.hash) {
    return true;
  }
  var selectors = [
    'ytmusic-nav-bar ytmusic-logo a',
    'ytmusic-logo a',
    'a#logo',
    'ytm-home-logo a',
    'a[href="' + targetPath + '"]',
    'a[href="/"]'
  ];
  for (var i = 0; i < selectors.length; i++) {
    var el = document.querySelector(selectors[i]);
    if (el && typeof el.click === 'function') {
      el.click();
      return true;
    }
  }
  return false;
})(__WEBAPPS_NAV_TARGET__);
