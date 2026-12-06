(function(css) {
  if (!css) return;
  var styleId = '__adblock_cosmetic_style';
  var el = document.getElementById(styleId);
  if (!el) {
    el = document.createElement('style');
    el.id = styleId;
    (document.head || document.documentElement).appendChild(el);
  }
  el.textContent = css;
})(__WEBAPPS_COSMETIC_CSS__);
