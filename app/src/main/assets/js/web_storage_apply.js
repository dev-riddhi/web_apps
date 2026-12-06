(function(ls, ss) {
  try {
    for (var k in ls) {
      if (Object.prototype.hasOwnProperty.call(ls, k)) {
        window.localStorage.setItem(k, ls[k]);
      }
    }
    for (var k2 in ss) {
      if (Object.prototype.hasOwnProperty.call(ss, k2)) {
        window.sessionStorage.setItem(k2, ss[k2]);
      }
    }
  } catch (e) {}
})(__WEBAPPS_LOCAL_STORAGE__, __WEBAPPS_SESSION_STORAGE__);
