const CACHE = "meyeh-dual-v6";
const ASSETS = [
  "/", "/static/style.css", "/static/app.js", "/static/manifest.webmanifest",
  "/static/images/guangfu-bg.png",
  "/static/images/bg-learning.png", "/static/images/bg-companion.png",
  "/static/icons/feature-notice.svg", "/static/icons/feature-hospital.svg",
  "/static/icons/feature-shopping.svg", "/static/icons/feature-travel.svg",
  "/static/icons/nav-home.png", "/static/icons/nav-phrases.png",
  "/static/icons/nav-history.png", "/static/icons/nav-user.png",
  "/static/icons/control-mic.svg", "/static/icons/control-upload.svg",
  "/static/icons/control-switch.svg", "/static/icons/control-play.svg",
  "/static/audio/phrase-1.wav", "/static/audio/phrase-2.wav", "/static/audio/phrase-3.wav",
  "/static/audio/phrase-4.wav", "/static/audio/phrase-5.wav", "/static/audio/phrase-6.wav"
];

self.addEventListener("install", (event) => {
  event.waitUntil(caches.open(CACHE).then((cache) => cache.addAll(ASSETS)).then(() => self.skipWaiting()));
});

self.addEventListener("activate", (event) => {
  event.waitUntil(caches.keys().then((keys) => Promise.all(
    keys.filter((key) => key !== CACHE).map((key) => caches.delete(key))
  )).then(() => self.clients.claim()));
});

self.addEventListener("fetch", (event) => {
  if (event.request.method !== "GET") return;
  const url = new URL(event.request.url);
  if (url.origin !== self.location.origin) return;
  if (url.pathname.startsWith("/api/")) return;

  if (url.pathname.startsWith("/static/audio/")) {
    event.respondWith(caches.match(event.request).then((cached) => cached || fetch(event.request).then((response) => {
      const copy = response.clone();
      caches.open(CACHE).then((cache) => cache.put(event.request, copy));
      return response;
    })));
    return;
  }

  event.respondWith(fetch(event.request).then((response) => {
    const copy = response.clone();
    caches.open(CACHE).then((cache) => cache.put(event.request, copy));
    return response;
  }).catch(() => caches.match(event.request).then((cached) => cached || caches.match("/"))));
});
