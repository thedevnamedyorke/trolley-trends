/*
 * Trolley Trends collector.
 *
 * Runs inside the app's WebView, on the supermarket's own site, after the user has
 * signed in there. It follows the "acquire" half of a shop's rules to fetch raw order
 * pages and hands each one to the app through the TrolleyBridge JavaScript interface.
 * It never parses anything (the Java rules engine does that) and never sends data
 * anywhere except to the app on the same phone.
 *
 * The app injects this file at document start, so the capture hook is in place
 * before the site's own scripts make their requests. The app then calls:
 *
 *   TrolleyCollector.listPages(acquire)        → posts listPage..., then listDone
 *   TrolleyCollector.details(acquire, ids)     → posts detail/detailError..., progress, then detailsDone
 *
 * Messages are JSON strings passed to TrolleyBridge.post().
 */
(function () {
  'use strict';
  if (window.TrolleyCollector) return;

  var captured = [];
  var MAX_CAPTURED = 50;

  function post(msg) {
    try {
      var b = window.TrolleyBridge;
      if (!b) return;
      // The app exposes either postMessage (web message listener, limited to the shop's own
      // origins) or post (older WebViews).
      if (b.postMessage) b.postMessage(JSON.stringify(msg)); else if (b.post) b.post(JSON.stringify(msg));
    } catch (e) { /* the app has gone away; nothing to do */ }
  }

  // The site's own request headers (for example its sign-in token), so the same
  // requests can be repeated for other orders. They never leave the page.
  var headerLog = [];
  function noteHeaders(url, h) {
    if (!url || !h) return;
    headerLog.push({ url: String(url), headers: h });
    if (headerLog.length > 30) headerLog.shift();
  }
  function headersOf(a, b) {
    var out = {};
    [b, a].forEach(function (h) {
      if (!h) return;
      if (typeof h.forEach === 'function' && !Array.isArray(h)) h.forEach(function (v, k) { out[k] = v; });
      else if (Array.isArray(h)) h.forEach(function (p) { out[p[0]] = p[1]; });
      else Object.keys(h).forEach(function (k) { out[k] = h[k]; });
    });
    return out;
  }

  function keep(url, body) {
    captured.push({ url: String(url), body: body, at: Date.now() });
    if (captured.length > MAX_CAPTURED) captured.shift();
  }

  // --- capture: keep copies of the site's own API responses -------------------
  // Only responses are copied; requests are not changed or repeated.
  (function installCapture() {
    var XHR = window.XMLHttpRequest;
    if (XHR && XHR.prototype) {
      var open = XHR.prototype.open, send = XHR.prototype.send;
      var setHeader = XHR.prototype.setRequestHeader;
      XHR.prototype.open = function (method, url) {
        this.__ttUrl = url;
        this.__ttHeaders = {};
        return open.apply(this, arguments);
      };
      XHR.prototype.setRequestHeader = function (k, v) {
        try { if (this.__ttHeaders) this.__ttHeaders[k] = v; } catch (e) { /* ignore */ }
        return setHeader.apply(this, arguments);
      };
      XHR.prototype.send = function () {
        var xhr = this;
        noteHeaders(xhr.__ttUrl, xhr.__ttHeaders);
        xhr.addEventListener('load', function () {
          try {
            var okStatus = xhr.status >= 200 && xhr.status < 300;
            if (okStatus && (xhr.responseType === '' || xhr.responseType === 'text')) keep(xhr.responseURL || xhr.__ttUrl, xhr.responseText);
          } catch (e) { /* binary response; ignore */ }
        });
        return send.apply(this, arguments);
      };
    }
    if (window.fetch) {
      var realFetch = window.fetch;
      window.fetch = function (input, init) {
        try { noteHeaders(typeof input === 'string' ? input : input && input.url, headersOf(init && init.headers, input && input.headers)); } catch (e) { /* ignore */ }
        return realFetch.apply(this, arguments).then(function (res) {
          try {
            var url = typeof input === 'string' ? input : (input && input.url) || res.url;
            var type = res.headers.get('content-type') || '';
            if (res.ok && (type.indexOf('json') >= 0 || type.indexOf('text') >= 0)) {
              res.clone().text().then(function (t) { keep(url, t); }, function () {});
            }
          } catch (e) { /* ignore */ }
          return res;
        });
      };
    }
  })();

  // --- helpers -----------------------------------------------------------------
  function sleep(ms) { return new Promise(function (r) { setTimeout(r, ms); }); }

  function escapeRegex(s) { return String(s).replace(/[.*+?^${}()|[\]\\]/g, '\\$&'); }

  function fill(template, vars) {
    return String(template).replace(/\{(\w+)\}/g, function (_, k) { return vars[k] != null ? vars[k] : ''; });
  }

  /** Waits for a captured response whose address matches, newer than `since`. */
  function waitForCapture(pattern, since, timeoutMs) {
    var re = new RegExp(pattern);
    var until = Date.now() + timeoutMs;
    return new Promise(function (resolve, reject) {
      (function poll() {
        for (var k = captured.length - 1; k >= 0; k--) {
          var c = captured[k];
          if (c.at >= since && re.test(c.url)) return resolve(c.body);
        }
        if (Date.now() > until) return reject(new Error('Timed out waiting for ' + pattern));
        setTimeout(poll, 100);
      })();
    });
  }

  function spaNavigate(path) {
    history.pushState({}, '', path);
    window.dispatchEvent(new PopStateEvent('popstate'));
  }

  /** Fetches a same-site page with the user's own session, as a normal page load would. */
  function fetchPage(url, a) {
    return fetch(url, { credentials: 'include' }).then(function (res) {
      if (!res.ok) throw new Error('HTTP ' + res.status);
      return res.text();
    }).then(function (html) {
      if (a.as !== 'text') return html;
      var doc = new DOMParser().parseFromString(html, 'text/html');
      var el = a.textOf ? doc.querySelector(a.textOf) : doc.body;
      if (!el) throw new Error('No ' + a.textOf + ' on the page');
      // innerText needs layout, so the element is attached off screen for a moment.
      var box = document.createElement('div');
      box.style.cssText = 'position:absolute;left:-99999px;top:0;width:800px;';
      box.appendChild(el);
      document.body.appendChild(box);
      var text = el.innerText;
      box.remove();
      return text;
    });
  }

  // --- order list -------------------------------------------------------------------
  function listPages(a) {
    var started = Date.now();
    var wait = a.waitMs || 2500;
    var run;
    if (a.strategy === 'fetch') {
      run = fetchPage(a.url, a).then(function (raw) {
        post({ type: 'listPage', page: 1, raw: raw });
      });
    } else if (a.strategy === 'capture') {
      run = waitForCapture(a.capture, 0, wait * 4).then(function (raw) {
        post({ type: 'listPage', page: 1, raw: raw });
        var max = (a.nextPage && a.nextPage.maxPages) || 1;
        var page = 2;
        function nextPage() {
          if (!a.nextPage || page > max) return Promise.resolve();
          var link = document.querySelector(fill(a.nextPage.click, { page: page }));
          if (!link) return Promise.resolve();
          var since = Date.now();
          link.click();
          return waitForCapture(a.capture, since, wait * 3).then(function (body) {
            post({ type: 'listPage', page: page, raw: body });
            page++;
            return sleep(300).then(nextPage);
          });
        }
        return nextPage();
      });
    } else {
      run = Promise.reject(new Error('Unknown strategy ' + a.strategy));
    }
    return run.then(function () {
      post({ type: 'listDone', ms: Date.now() - started });
    }, function (e) {
      post({ type: 'listError', error: String(e && e.message || e) });
    });
  }

  // --- order details ----------------------------------------------------------------
  /** Repeats the site's own API request for one order, with the headers it used itself. */
  function replay(a, id) {
    var re = new RegExp(a.replay.headersFrom);
    var h = null;
    for (var k = headerLog.length - 1; k >= 0; k--) if (re.test(headerLog[k].url)) { h = headerLog[k].headers; break; }
    if (!h) return Promise.reject(new Error('no headers to replay'));
    return fetch(fill(a.replay.url, { orderId: encodeURIComponent(id) }), { credentials: 'include', headers: h })
      .then(function (res) {
        if (!res.ok) throw new Error('HTTP ' + res.status);
        return res.text();
      });
  }

  function details(a, ids) {
    var wait = a.waitMs || 2200;
    var pause = a.pauseMs || 150;
    var done = 0, next = 0;
    var canReplay = !!a.replay;
    var workers = Math.max(1, Math.min(a.concurrency || 1, 6));

    function viaPage(id) {
      if (a.strategy === 'fetch') return fetchPage(fill(a.url, { orderId: encodeURIComponent(id) }), a);
      if (a.navigate === 'spa') {
        var since = Date.now();
        spaNavigate(fill(a.path, { orderId: encodeURIComponent(id) }));
        return waitForCapture(fill(a.capture, { orderId: escapeRegex(id) }), since, wait * 3);
      }
      return Promise.reject(new Error('This acquire setup is not supported'));
    }

    function one(id) {
      var run;
      if (canReplay) {
        run = replay(a, id).catch(function () {
          // Replay didn't work on this site today: fall back to opening each order, one at a time.
          canReplay = false;
          workers = 1;
          return viaPage(id);
        });
      } else {
        run = viaPage(id);
      }
      return run.then(function (raw) {
        post({ type: 'detail', orderId: id, raw: raw });
      }, function (e) {
        post({ type: 'detailError', orderId: id, error: String(e && e.message || e) });
      }).then(function () {
        done++;
        post({ type: 'progress', done: done, total: ids.length });
        return sleep(pause);
      });
    }

    function worker(n) {
      if (n >= workers && n > 0) return Promise.resolve();
      if (next >= ids.length) return Promise.resolve();
      var id = ids[next++];
      return one(id).then(function () { return worker(n); });
    }

    // Opening order pages in one tab can't run in parallel, so that path stays single file.
    var parallel = (canReplay || a.strategy === 'fetch') ? workers : 1;
    if (!canReplay && a.strategy !== 'fetch') workers = 1;
    var pool = [];
    for (var w = 0; w < parallel; w++) pool.push(worker(w));
    return Promise.all(pool).then(function () {
      // Anything left over if workers were cut back to one.
      return worker(0);
    }).then(function () { post({ type: 'detailsDone' }); });
  }

  window.TrolleyCollector = { listPages: listPages, details: details, version: 2 };
})();
