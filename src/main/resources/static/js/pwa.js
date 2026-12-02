// Registra el service worker (PWA instalable y app Android). Sin soporte, la web funciona igual.
if ("serviceWorker" in navigator) {
  addEventListener("load", () => navigator.serviceWorker.register("/sw.js").catch(() => {}));
}
