// Service worker mínimo: guarda la "cáscara" de la app (portada e iconos).
// El material del portal NO se guarda: siempre se carga en vivo y protegido desde Google.
const CACHE = 'academia-v3';
const ARCHIVOS = ['./', 'index.html', 'manifest.webmanifest', 'icon-192.png', 'icon-512.png', 'apple-touch-icon.png', 'favicon-32.png'];

self.addEventListener('install', e => {
  e.waitUntil(caches.open(CACHE).then(c => c.addAll(ARCHIVOS)).then(() => self.skipWaiting()));
});
self.addEventListener('activate', e => {
  e.waitUntil(caches.keys().then(ks => Promise.all(ks.filter(k => k !== CACHE).map(k => caches.delete(k)))).then(() => self.clients.claim()));
});
self.addEventListener('fetch', e => {
  const url = new URL(e.request.url);
  if (url.origin !== location.origin) return;   // nada de Google pasa por aquí
  // Primero lo guardado (abre al instante) y, a la vez, se actualiza para la próxima vez
  const red = fetch(e.request).then(r => {
    if (r.ok) { const copia = r.clone(); caches.open(CACHE).then(c => c.put(e.request, copia)); }
    return r;
  });
  e.waitUntil(red.catch(() => {}));
  e.respondWith(caches.match(e.request, { ignoreSearch: true }).then(g => g || red.catch(() => caches.match('index.html'))));
});
