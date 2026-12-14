(() => {
  try {
    const qaOrExcluded = new URLSearchParams(location.search).get("rill_analytics") === "off" || location.hostname !== "rill.kigo.ke" || navigator.webdriver || /bot|crawler|spider|preview|prefetch/i.test(navigator.userAgent);
    if (qaOrExcluded) {
      document.querySelectorAll("a.dl").forEach(link => {
        const target = new URL(link.href, location.href);
        target.searchParams.set("rill_analytics", "off");
        link.href = target.href;
      });
      return;
    }
    if (document.visibilityState !== "visible") return;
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
    const post = (event) => {
      const day = currentDay();
      const visitor = getVisitor(day);
      const eventId = randomId();
      const payload = JSON.stringify({ day, visitor, eventId, event });
      const send = () => fetch("/api/analytics/site", { method: "POST", headers: { "Content-Type": "application/json" }, body: payload, keepalive: true }).then(r => r.ok).catch(() => false);
      send().then(ok => { if (!ok) setTimeout(send, 1500); });
    };
    post("visit");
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
      post("download_click");
    };
    document.addEventListener("click", onDownloadActivation, true);
    document.addEventListener("auxclick", onDownloadActivation, true);
  } catch (_) {}
})();
