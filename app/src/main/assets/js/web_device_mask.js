(function(cfg) {
  if (!cfg || window.__webAppsDeviceMaskInstalled) return;
  window.__webAppsDeviceMaskInstalled = true;

  function defineNavProp(prop, value) {
    try {
      Object.defineProperty(Navigator.prototype, prop, {
        configurable: true,
        enumerable: true,
        get: function() { return value; }
      });
    } catch (_) {
      try {
        Object.defineProperty(navigator, prop, {
          configurable: true,
          enumerable: true,
          get: function() { return value; }
        });
      } catch (__) {}
    }
  }

  defineNavProp('userAgent', cfg.ua);
  defineNavProp('appVersion', cfg.appVersion);
  defineNavProp('platform', cfg.platform);
  defineNavProp('oscpu', cfg.oscpu);

  var brands = [
    { brand: 'Chromium', version: cfg.majorVersion },
    { brand: 'Google Chrome', version: cfg.majorVersion },
    { brand: 'Not:A-Brand', version: '24' }
  ];
  var fullVersionList = [
    { brand: 'Chromium', version: cfg.fullVersion },
    { brand: 'Google Chrome', version: cfg.fullVersion },
    { brand: 'Not:A-Brand', version: '24.0.0.0' }
  ];
  var highEntropy = {
    architecture: cfg.chArch,
    bitness: cfg.chBitness,
    brands: brands,
    formFactors: [cfg.formFactor],
    fullVersionList: fullVersionList,
    mobile: !!cfg.mobile,
    model: cfg.chModel,
    platform: cfg.chPlatform,
    platformVersion: cfg.chPlatformVersion,
    uaFullVersion: cfg.fullVersion,
    wow64: false
  };

  var maskedUaData = {
    brands: brands,
    mobile: !!cfg.mobile,
    platform: cfg.chPlatform,
    getHighEntropyValues: function(hints) {
      var out = {
        brands: brands,
        mobile: !!cfg.mobile,
        platform: cfg.chPlatform
      };
      if (Array.isArray(hints)) {
        for (var i = 0; i < hints.length; i++) {
          var key = hints[i];
          if (Object.prototype.hasOwnProperty.call(highEntropy, key)) {
            out[key] = highEntropy[key];
          }
        }
      }
      return Promise.resolve(out);
    },
    toJSON: function() {
      return {
        brands: brands,
        mobile: !!cfg.mobile,
        platform: cfg.chPlatform
      };
    }
  };

  defineNavProp('userAgentData', maskedUaData);
})(__WEBAPPS_MASK_CONFIG__);
