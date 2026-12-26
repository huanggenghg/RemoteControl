/*
 * opub.cn first-party traffic measurement.
 *
 * One page view is recorded when a tracked page becomes visible. Download
 * events are recorded when an APK or ZIP link on an AutoClick page is clicked.
 * No cookies, local storage, fingerprints, or third-party requests are used.
 */
(function () {
  'use strict';

  var host = String(location.hostname || '').toLowerCase();
  if (host !== 'opub.cn' && host !== 'www.opub.cn') return;

  var ENDPOINT = '/opub-analytics/collect';
  var path = String(location.pathname || '/');
  if (/\/index\.html$/i.test(path)) path = path.replace(/index\.html$/i, '');
  if (path === '/index.html' || path === '') path = '/';
  if (path.charAt(path.length - 1) !== '/') path += '/';

  var page = null;
  if (path === '/') page = 'home';
  else if (path === '/autoclick/') page = 'autoclick';
  else if (path === '/autoclick/guide/') page = 'autoclick_guide';
  else if (path === '/autoclick/privacy/') page = 'autoclick_privacy';
  if (!page) return;

  function send(payload) {
    var body = JSON.stringify(payload);
    try {
      if (navigator.sendBeacon &&
          navigator.sendBeacon(ENDPOINT, new Blob([body], {type: 'text/plain;charset=UTF-8'}))) {
        return;
      }
    } catch (ignore) {}
    try {
      if (typeof fetch === 'function') {
        fetch(ENDPOINT, {
          method: 'POST',
          body: body,
          keepalive: true,
          mode: 'same-origin',
          credentials: 'omit',
          headers: {'Content-Type': 'text/plain;charset=UTF-8'}
        }).catch(function () {});
      }
    } catch (ignore) {}
  }

  var pageviewReported = false;
  function reportPageview() {
    if (pageviewReported) return;
    pageviewReported = true;
    send({type: 'pageview', page: page});
  }

  function onVisibilityChange() {
    if (document.visibilityState === 'visible' || !document.visibilityState) {
      if (document.removeEventListener) {
        document.removeEventListener('visibilitychange', onVisibilityChange);
      }
      reportPageview();
    }
  }

  if (document.visibilityState === 'visible' || !document.visibilityState) {
    reportPageview();
  } else if (document.addEventListener) {
    document.addEventListener('visibilitychange', onVisibilityChange);
  }

  var recentDownloads = {};
  function trackDownload(event) {
    if (!event || event.defaultPrevented) return;
    var node = event.target;
    while (node && node !== document && !(node.tagName === 'A' && node.href)) {
      node = node.parentElement;
    }
    if (!node || node === document) return;
    var url;
    try {
      url = new URL(node.href, location.href);
    } catch (ignore) {
      return;
    }
    if (url.hostname !== 'opub.cn' && url.hostname !== 'www.opub.cn') return;
    var match = /^\/autoclick\/downloads\/([A-Za-z0-9][A-Za-z0-9._-]{0,120}\.(?:apk|zip))$/i.exec(url.pathname);
    if (!match) return;
    var file = match[1];
    var now = Date.now();
    if (recentDownloads[file] && now - recentDownloads[file] < 1500) return;
    recentDownloads[file] = now;
    send({type: 'download', page: page, file: file});
  }

  if (page === 'autoclick' || page === 'autoclick_guide' || page === 'autoclick_privacy') {
    if (document.addEventListener) {
      document.addEventListener('click', trackDownload, true);
    }
  }
})();
