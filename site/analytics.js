(() => {
  try {
    const qaOrExcluded = new URLSearchParams(location.search).get("rill_analytics") === "off" || !["rill.kigo.ke", "rill.aqutte.co.ke"].includes(location.hostname) || navigator.webdriver || /bot|crawler|spider|preview|prefetch/i.test(navigator.userAgent);
    if (qaOrExcluded) {
      document.querySelectorAll("a.dl").forEach(link => {
        const target = new URL(link.href, location.href);
        target.searchParams.set("rill_analytics", "off");
        link.href = target.href;
      });
      return;
    }
    const currentDay = () => new Intl.DateTimeFormat("en-CA", { timeZone: "Africa/Nairobi", year: "numeric", month: "2-digit", day: "2-digit" }).format(new Date());
    const randomId = () => Array.from(crypto.getRandomValues(new Uint8Array(16)), b => b.toString(16).padStart(2, "0")).join("");
    const key = "rill-analytics-day";
    const getVisitor = day => {
      let saved;
      try { saved = JSON.parse(localStorage.getItem(key) || "null"); } catch (_) {}
      if (saved && saved.day === day && /^[a-f0-9]{32}$/.test(saved.visitor || "")) return saved.visitor;
      const bytes = crypto.getRandomValues(new Uint8Array(16));
      saved = { day, visitor: Array.from(bytes, b => b.toString(16).padStart(2, "0")).join("") };
      localStorage.setItem(key, JSON.stringify(saved));
      return saved.visitor;
    };
    // Where this visit came from: ?utm_source / ?ref, else the referring site's name, else "direct".
    const source = () => {
      const clean = v => String(v || "").toLowerCase().replace(/^(www|m|l|lm|mobile)\./, "").replace(/[^a-z0-9.-]/g, "").slice(0, 63);
      const params = new URLSearchParams(location.search);
      const tagged = clean(params.get("utm_source") || params.get("ref"));
      if (/^[a-z0-9]/.test(tagged)) return tagged;
      try {
        const host = clean(new URL(document.referrer).hostname);
        if (host && !["rill.kigo.ke", "rill.aqutte.co.ke"].includes(host) && /^[a-z0-9]/.test(host)) return host;
      } catch (_) {}
      return "direct";
    };
    // Coarse phone type only: Rill is Android-only, so iPhone visitors are the ones it loses.
    const device = () => {
      const ua = navigator.userAgent || "";
      if (/android/i.test(ua)) return "android";
      if (/iphone|ipad|ipod/i.test(ua) || (/macintosh/i.test(ua) && navigator.maxTouchPoints > 1)) return "ios";
      if (/windows|macintosh|linux|cros/i.test(ua)) return "desktop";
      return "other";
    };
    const post = (event, extra = {}) => {
      const day = currentDay();
      const visitor = getVisitor(day);
      const eventId = randomId();
      const payload = JSON.stringify(event === "visit" ? { day, visitor, eventId, event, source: source(), device: device() } : { day, visitor, eventId, event, ...extra });
      const send = () => fetch("/api/analytics/site", { method: "POST", headers: { "Content-Type": "application/json" }, body: payload, keepalive: true }).then(r => r.ok).catch(() => false);
      send().then(ok => { if (!ok) setTimeout(send, 1500); });
    };
    // A page opened in a background tab counts once it is actually looked at.
    if (document.visibilityState === "visible") post("visit");
    else {
      const onVisible = () => {
        if (document.visibilityState !== "visible") return;
        document.removeEventListener("visibilitychange", onVisible);
        post("visit");
      };
      document.addEventListener("visibilitychange", onVisible);
    }
    const lastActivation = new WeakMap();
    const onDownloadActivation = e => {
      const link = e.target.closest("a.dl");
      if (!link || !e.isTrusted || e.defaultPrevented || (e.type === "click" && e.button !== 0) || (e.type === "auxclick" && e.button !== 1)) return;
      if (lastActivation.get(link) === e.timeStamp) return;
      lastActivation.set(link, e.timeStamp);
      try {
        const target = new URL(link.href, location.href);
        if (target.origin === location.origin && target.pathname === "/download") {
          target.searchParams.set("rill_redirect", randomId());
          link.href = target.href;
        }
      } catch (_) {}
      const placement = /^[a-z]{1,20}$/.test(link.dataset ? link.dataset.placement || "" : "") ? link.dataset.placement : "other";
      post("download_click", { placement });
    };
    document.addEventListener("click", onDownloadActivation, true);
    document.addEventListener("auxclick", onDownloadActivation, true);
  } catch (_) {}
})();
