(() => {
  "use strict";

  const config = window.PLAUSIBLE_CONFIG;
  const endpoint = "https://plausible.io/api/event";
  const pageUrl = document.querySelector('link[rel="canonical"]')?.href ||
    window.location.origin + window.location.pathname;

  function send(name, placement) {
    if (config?.enabled !== true || !config.domain) return;
    const event = { name, url: pageUrl, domain: config.domain };
    if (placement) event.props = { placement };
    if (name === "pageview" && document.referrer) event.referrer = new URL(document.referrer).origin;
    fetch(endpoint, {
      method: "POST",
      headers: { "Content-Type": "text/plain" },
      body: JSON.stringify(event),
      keepalive: true,
      credentials: "omit"
    }).catch(() => {});
  }

  window.PlumeMeasurement = {
    trackDownloaderCopy(placement) {
      send("downloader_code_copy", placement);
    }
  };

  document.addEventListener("DOMContentLoaded", () => {
    send("pageview");
    const apk = "https://github.com/aradhyas8/Plume_Launcher/releases/";
    document.querySelectorAll('a[href="https://play.google.com/store/apps/details?id=dev.plume"]').forEach((link) => {
      link.addEventListener("click", () => send("google_play_click", link.dataset.placement || "content"));
      link.addEventListener("auxclick", (event) => {
        if (event.button === 1) send("google_play_click", link.dataset.placement || "content");
      });
    });
    document.querySelectorAll('a[href^="' + apk + '"]').forEach((link) => {
      if (!link.href.endsWith("/Plume.apk") && !/\/Plume-[^/]+\.apk$/.test(link.href)) return;
      link.addEventListener("click", () => send("official_apk_click", link.dataset.placement || "content"));
      link.addEventListener("auxclick", (event) => {
        if (event.button === 1) send("official_apk_click", link.dataset.placement || "content");
      });
    });
    if (!navigator.clipboard?.writeText) return;
    document.querySelectorAll("[data-downloader-copy]").forEach((button) => {
      button.hidden = false;
      button.addEventListener("click", async () => {
        const status = button.closest("#install").querySelector('[role="status"]');
        try {
          await navigator.clipboard.writeText(button.dataset.downloaderCopy);
          status.textContent = "Downloader code copied.";
          send("downloader_code_copy", button.dataset.placement);
        } catch {
          status.textContent = "Copy failed. You can select the code and copy it.";
        }
      });
    });
  });
})();
