(function() {
  try {
    var ls = {};
    for (var i = 0; i < window.localStorage.length; i++) {
      var k = window.localStorage.key(i);
      if (k !== null) ls[k] = String(window.localStorage.getItem(k));
    }
    var ss = {};
    for (var j = 0; j < window.sessionStorage.length; j++) {
      var k2 = window.sessionStorage.key(j);
      if (k2 !== null) ss[k2] = String(window.sessionStorage.getItem(k2));
    }
    return JSON.stringify({ localStorage: ls, sessionStorage: ss });
  } catch (e) {
    return "{}";
  }
})();
