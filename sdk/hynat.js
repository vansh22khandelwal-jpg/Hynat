(function () {
  "use strict";

  if (window.Hynat) return;

  function send(action, data) {
    var bridge = window.HynatBridge;
    if (!bridge || typeof bridge.postMessage !== "function") {
      console.warn("Hynat: Native Android bridge is unavailable.");
      return false;
    }

    bridge.postMessage(JSON.stringify({
      action: action,
      data: data || {}
    }));
    return true;
  }

  var api = {
    toast: function (message) {
      return send("toast", { message: String(message) });
    },

    alert: function (title, message) {
      return send("alert", {
        title: String(title),
        message: String(message)
      });
    },

    vibrate: function (duration) {
      var value = Number(duration);
      if (!Number.isFinite(value)) value = 200;
      value = Math.max(1, Math.min(5000, Math.round(value)));
      return send("vibrate", { duration: value });
    },

    share: function (text, url) {
      return send("share", {
        text: String(text || ""),
        url: String(url || "")
      });
    },

    notify: function (title, message) {
      return send("notify", {
        title: String(title || "Hynat"),
        message: String(message || "")
      });
    },

    exit: function () {
      return send("exit", {});
    }
  };

  Object.defineProperty(api, "isNative", {
    enumerable: true,
    get: function () {
      return !!window.HynatBridge;
    }
  });

  window.Hynat = Object.freeze(api);
})();
