// Met l'app en cache pour qu'elle s'ouvre sans réseau. Changer la version à chaque mise à jour du code.
const CACHE = 'v6';
// skipWaiting : la nouvelle version s'applique dès la prochaine ouverture, sans fermer toutes les fenêtres.
self.addEventListener('install', e => {
  self.skipWaiting();
  e.waitUntil(caches.open(CACHE).then(c => c.addAll(['./', 'index.html', 'zip.js', 'manifest.json', 'icon-192.png', 'icon-512.png'])));
});
self.addEventListener('activate', e => e.waitUntil(
  caches.keys().then(ks => Promise.all(ks.filter(k => k !== CACHE).map(k => caches.delete(k))))));
self.addEventListener('fetch', e => e.respondWith(caches.match(e.request).then(r => r || fetch(e.request))));
