package com.example.inspector.engine

import org.json.JSONObject

/**
 * Generates isolated, idempotent JavaScript instrumentation injected into live WebView pages.
 * Every bridge message includes a per-session cryptographic token enclosed inside an IIFE so
 * untrusted page scripts cannot read the token or forge messages to the native layer.
 */
object InspectorScripts {

    fun buildBootstrapScript(sessionToken: String): String {
        val safeToken = JSONObject.quote(sessionToken)
        return """
(function(TOKEN) {
  try {
    if (window.__prismInspectorToken === TOKEN) return;
    window.__prismInspectorToken = TOKEN;

    var INTERNAL_ATTR = 'data-prism-internal';
    var nextId = 1;
    var nodeToId = new WeakMap();
    var idToNode = new Map();
    var originalInlineStyles = new WeakMap();
    var pickerActive = false;
    var highlightEl = null;
    var highlightLabel = null;
    var lastLcp = null;
    var clsTotal = 0;
    var clsSupported = false;
    var lcpSupported = false;
    var jsErrorCount = 0;

    function postNative(type, payload) {
      try {
        if (window.__prismBridge && typeof window.__prismBridge.post === 'function') {
          var str = JSON.stringify(payload);
          if (str.length > 60000) {
            str = str.slice(0, 60000);
          }
          window.__prismBridge.post(TOKEN, type, str);
        }
      } catch (e) {}
    }

    function isInternal(el) {
      return !!(el && el.nodeType === 1 && el.getAttribute && el.getAttribute(INTERNAL_ATTR) === 'true');
    }

    function getNodeId(el) {
      if (!el || el.nodeType !== 1) return null;
      var existing = nodeToId.get(el);
      if (existing) return existing;
      var id = 'n' + (nextId++);
      nodeToId.set(el, id);
      idToNode.set(id, el);
      return id;
    }

    function getElementByIdSafe(nodeId) {
      var el = idToNode.get(nodeId);
      if (el && el.isConnected) return el;
      return null;
    }

    function buildCssSelector(el) {
      if (!el || el.nodeType !== 1) return '';
      if (el.id) {
        try { return '#' + CSS.escape(el.id); } catch (_) { return '#' + el.id; }
      }
      var parts = [];
      var cur = el;
      var guard = 0;
      while (cur && cur.nodeType === 1 && guard < 6) {
        var tag = cur.tagName.toLowerCase();
        if (cur.id) {
          parts.unshift('#' + cur.id);
          break;
        }
        var cls = '';
        if (cur.classList && cur.classList.length > 0) {
          var clsArr = [];
          for (var i = 0; i < Math.min(cur.classList.length, 2); i++) {
            clsArr.push('.' + cur.classList[i]);
          }
          cls = clsArr.join('');
        }
        var nth = '';
        if (cur.parentElement) {
          var siblings = cur.parentElement.children;
          var sameTag = 0;
          var index = 0;
          for (var s = 0; s < siblings.length; s++) {
            if (siblings[s].tagName === cur.tagName) {
              sameTag++;
              if (siblings[s] === cur) index = sameTag;
            }
          }
          if (sameTag > 1) nth = ':nth-of-type(' + index + ')';
        }
        parts.unshift(tag + cls + nth);
        cur = cur.parentElement;
        guard++;
      }
      return parts.join(' > ');
    }

    function formatValue(val, depth) {
      depth = depth || 0;
      if (val === null) return 'null';
      if (val === undefined) return 'undefined';
      var t = typeof val;
      if (t === 'string') return depth > 0 ? JSON.stringify(val) : val;
      if (t === 'number' || t === 'boolean' || t === 'bigint') return String(val);
      if (t === 'function') return '[Function ' + (val.name || 'anonymous') + ']';
      if (val instanceof Error) return (val.name || 'Error') + ': ' + val.message + (val.stack ? '\n' + val.stack.split('\n').slice(0, 4).join('\n') : '');
      if (val instanceof Element) {
        var idStr = val.id ? '#' + val.id : '';
        var clsStr = (val.className && typeof val.className === 'string') ? '.' + val.className.trim().split(/\s+/).slice(0, 2).join('.') : '';
        return '<' + val.tagName.toLowerCase() + idStr + clsStr + '>';
      }
      if (depth >= 2) return Array.isArray(val) ? '[Array(' + val.length + ')]' : '[Object]';
      try {
        if (Array.isArray(val)) {
          var items = val.slice(0, 20).map(function(x) { return formatValue(x, depth + 1); });
          if (val.length > 20) items.push('...(' + (val.length - 20) + ' more)');
          return '[' + items.join(', ') + ']';
        }
        var keys = Object.keys(val).slice(0, 20);
        var pairs = keys.map(function(k) {
          return k + ': ' + formatValue(val[k], depth + 1);
        });
        if (Object.keys(val).length > 20) pairs.push('...');
        return '{ ' + pairs.join(', ') + ' }';
      } catch (e) {
        return String(val);
      }
    }

    // 1. Console instrumentation (idempotent)
    if (!window.__prismConsoleHooked) {
      window.__prismConsoleHooked = true;
      ['log', 'info', 'warn', 'error', 'debug'].forEach(function(level) {
        var orig = console[level];
        console[level] = function() {
          try {
            var args = [];
            for (var i = 0; i < arguments.length; i++) {
              args.push(formatValue(arguments[i], 0));
            }
            if (level === 'error') jsErrorCount++;
            postNative('console', {
              level: level,
              message: args.join(' '),
              source: location.href,
              ts: Date.now()
            });
          } catch (_) {}
          if (typeof orig === 'function') {
            return orig.apply(console, arguments);
          }
        };
      });

      window.addEventListener('error', function(ev) {
        jsErrorCount++;
        postNative('console', {
          level: 'error',
          message: (ev.message || 'Uncaught Error') + (ev.error && ev.error.stack ? '\n' + ev.error.stack.split('\n').slice(0, 4).join('\n') : ''),
          source: ev.filename || location.href,
          line: ev.lineno || 0,
          ts: Date.now()
        });
      });

      window.addEventListener('unhandledrejection', function(ev) {
        jsErrorCount++;
        postNative('console', {
          level: 'error',
          message: 'Unhandled Promise Rejection: ' + formatValue(ev.reason, 0),
          source: location.href,
          ts: Date.now()
        });
      });
    }

    // 2. Fetch & XMLHttpRequest instrumentation (idempotent)
    if (!window.__prismNetworkHooked) {
      window.__prismNetworkHooked = true;
      window.__prismNetworkHookTime = (typeof performance !== 'undefined' && performance.now) ? performance.now() : 0;

      function summarizeBody(body) {
        try {
          if (body === null || body === undefined) return null;
          if (typeof body === 'string') return body.slice(0, 1500);
          if (typeof URLSearchParams !== 'undefined' && body instanceof URLSearchParams) return body.toString().slice(0, 1500);
          if (typeof FormData !== 'undefined' && body instanceof FormData) {
            var pairs = [];
            body.forEach(function(v, k) {
              pairs.push(k + '=' + (typeof v === 'string' ? v.slice(0, 80) : '[File]'));
            });
            return '[FormData] ' + pairs.join('&').slice(0, 1400);
          }
          if (typeof Blob !== 'undefined' && body instanceof Blob) return '[Blob ' + body.size + ' bytes]';
          if (typeof ArrayBuffer !== 'undefined' && (body instanceof ArrayBuffer || ArrayBuffer.isView(body))) {
            return '[Binary ' + body.byteLength + ' bytes]';
          }
          return String(body).slice(0, 1500);
        } catch (_) {
          return null;
        }
      }

      var origFetch = window.fetch;
      if (typeof origFetch === 'function') {
        window.fetch = function(input, init) {
          var start = performance.now();
          var url = '';
          var method = (init && init.method) ? String(init.method).toUpperCase() : 'GET';
          var reqHeaders = {};
          var reqBody = summarizeBody(init && init.body);
          try {
            if (typeof input === 'string') {
              url = new URL(input, location.href).href;
            } else if (input && input.url) {
              url = new URL(input.url, location.href).href;
              if (!init || !init.method) method = (input.method || 'GET').toUpperCase();
            }
            if (init && init.headers) {
              if (init.headers instanceof Headers) {
                init.headers.forEach(function(v, k) { reqHeaders[k] = v; });
              } else if (Array.isArray(init.headers)) {
                init.headers.forEach(function(pair) { if (pair.length >= 2) reqHeaders[pair[0]] = pair[1]; });
              } else {
                Object.keys(init.headers).forEach(function(k) { reqHeaders[k] = String(init.headers[k]); });
              }
            }
          } catch (_) {}

          return origFetch.apply(this, arguments).then(function(resp) {
            var dur = performance.now() - start;
            var respHeaders = {};
            try {
              resp.headers.forEach(function(v, k) { respHeaders[k] = v; });
            } catch (_) {}
            var contentLen = resp.headers ? parseInt(resp.headers.get('content-length') || '-1', 10) : -1;
            var isOpaque = resp.type === 'opaque' || resp.type === 'opaqueredirect';
            var limitNote = isOpaque ? 'Opaque CORS response: status, headers, and body are restricted by browser security policy.' : null;

            var emit = function(preview, computedSize) {
              postNative('network', {
                url: url || resp.url || '',
                method: method,
                status: isOpaque ? null : resp.status,
                statusText: resp.statusText || '',
                resourceType: 'fetch',
                durationMs: Math.round(dur * 10) / 10,
                size: contentLen > 0 ? contentLen : (computedSize >= 0 ? computedSize : null),
                requestHeaders: reqHeaders,
                responseHeaders: respHeaders,
                requestBodyPreview: reqBody,
                responsePreview: preview,
                sourceLayer: 'Fetch Hook',
                limitationNote: limitNote,
                ts: Date.now()
              });
            };

            try {
              var ct = (resp.headers.get('content-type') || '').toLowerCase();
              if (!isOpaque && (ct.indexOf('json') >= 0 || ct.indexOf('text') >= 0 || ct.indexOf('xml') >= 0 || ct.indexOf('javascript') >= 0)) {
                resp.clone().text().then(function(txt) {
                  emit(txt.slice(0, 3500), txt.length);
                }).catch(function() { emit(null, -1); });
              } else {
                emit(null, -1);
              }
            } catch (_) {
              emit(null, -1);
            }
            return resp;
          }).catch(function(err) {
            var dur = performance.now() - start;
            postNative('network', {
              url: url,
              method: method,
              status: 0,
              statusText: String(err && err.message ? err.message : 'Network Error'),
              resourceType: 'fetch',
              durationMs: Math.round(dur * 10) / 10,
              size: null,
              requestHeaders: reqHeaders,
              responseHeaders: {},
              requestBodyPreview: reqBody,
              responsePreview: null,
              sourceLayer: 'Fetch Hook',
              limitationNote: null,
              ts: Date.now()
            });
            throw err;
          });
        };
      }

      var origOpen = XMLHttpRequest.prototype.open;
      var origSetHeader = XMLHttpRequest.prototype.setRequestHeader;
      var origSend = XMLHttpRequest.prototype.send;

      XMLHttpRequest.prototype.open = function(method, url) {
        this.__prismMethod = String(method || 'GET').toUpperCase();
        try {
          this.__prismUrl = new URL(url, location.href).href;
        } catch (_) {
          this.__prismUrl = String(url || '');
        }
        this.__prismReqHeaders = {};
        return origOpen.apply(this, arguments);
      };

      XMLHttpRequest.prototype.setRequestHeader = function(name, value) {
        if (this.__prismReqHeaders) {
          this.__prismReqHeaders[name] = value;
        }
        return origSetHeader.apply(this, arguments);
      };

      XMLHttpRequest.prototype.send = function(body) {
        var xhr = this;
        var start = performance.now();
        var reqBody = summarizeBody(body);
        xhr.addEventListener('loadend', function() {
          try {
            var dur = performance.now() - start;
            var respHeaders = {};
            var rawHeaders = xhr.getAllResponseHeaders() || '';
            rawHeaders.trim().split(/[\r\n]+/).forEach(function(line) {
              var idx = line.indexOf(':');
              if (idx > 0) {
                respHeaders[line.slice(0, idx).trim()] = line.slice(idx + 1).trim();
              }
            });
            var preview = null;
            var size = null;
            if (!xhr.responseType || xhr.responseType === 'text') {
              var txt = xhr.responseText || '';
              size = txt.length;
              preview = txt.slice(0, 3500);
            }
            postNative('network', {
              url: xhr.__prismUrl || xhr.responseURL || '',
              method: xhr.__prismMethod || 'GET',
              status: xhr.status || null,
              statusText: xhr.statusText || '',
              resourceType: 'xhr',
              durationMs: Math.round(dur * 10) / 10,
              size: size,
              requestHeaders: xhr.__prismReqHeaders || {},
              responseHeaders: respHeaders,
              requestBodyPreview: reqBody,
              responsePreview: preview,
              sourceLayer: 'XHR Hook',
              limitationNote: null,
              ts: Date.now()
            });
          } catch (_) {}
        });
        return origSend.apply(this, arguments);
      };
    }

    // 3. PerformanceObserver for LCP, CLS, and Resource timings
    if (!window.__prismPerfHooked && typeof PerformanceObserver === 'function') {
      window.__prismPerfHooked = true;
      try {
        var lcpObs = new PerformanceObserver(function(list) {
          var entries = list.getEntries();
          if (entries.length > 0) {
            lastLcp = entries[entries.length - 1].startTime;
            lcpSupported = true;
          }
        });
        lcpObs.observe({ type: 'largest-contentful-paint', buffered: true });
      } catch (_) {}

      try {
        var clsObs = new PerformanceObserver(function(list) {
          clsSupported = true;
          list.getEntries().forEach(function(entry) {
            if (!entry.hadRecentInput && typeof entry.value === 'number') {
              clsTotal += entry.value;
            }
          });
        });
        clsObs.observe({ type: 'layout-shift', buffered: true });
      } catch (_) {}

      try {
        var resObs = new PerformanceObserver(function(list) {
          list.getEntries().forEach(function(r) {
            if (!r || !r.name) return;
            var isFetchOrXhr = r.initiatorType === 'fetch' || r.initiatorType === 'xmlhttprequest';
            if (isFetchOrXhr && typeof window.__prismNetworkHookTime === 'number' && r.startTime >= window.__prismNetworkHookTime) {
              return;
            }
            var tSize = (typeof r.transferSize === 'number' && r.transferSize > 0) ? r.transferSize :
              ((typeof r.encodedBodySize === 'number' && r.encodedBodySize > 0) ? r.encodedBodySize : null);
            var limitNote = (tSize === null) ? 'Cross-origin resource without Timing-Allow-Origin: transfer size and headers are hidden by browser.' : null;
            postNative('network', {
              url: r.name,
              method: 'GET',
              status: (typeof r.responseStatus === 'number' && r.responseStatus > 0) ? r.responseStatus : null,
              statusText: '',
              resourceType: r.initiatorType || 'other',
              durationMs: Math.round((r.duration || 0) * 10) / 10,
              size: tSize,
              requestHeaders: {},
              responseHeaders: {},
              responsePreview: null,
              sourceLayer: 'Resource Timing API',
              limitationNote: limitNote,
              ts: Date.now()
            });
          });
        });
        resObs.observe({ type: 'resource', buffered: true });
      } catch (_) {}
    }

    // 4. Live Highlighter Overlay & Element Picker
    function ensureHighlighter() {
      if (highlightEl && highlightEl.isConnected) return;
      highlightEl = document.createElement('div');
      highlightEl.setAttribute(INTERNAL_ATTR, 'true');
      highlightEl.style.cssText = 'position:fixed;pointer-events:none;z-index:2147483646;border:1.5px solid #9B87F5;background:rgba(155,135,245,0.18);box-sizing:border-box;display:none;transition:all 60ms ease-out;';
      highlightLabel = document.createElement('div');
      highlightLabel.setAttribute(INTERNAL_ATTR, 'true');
      highlightLabel.style.cssText = 'position:fixed;pointer-events:none;z-index:2147483647;background:#12151D;color:#ECEFF6;border:1px solid #9B87F5;border-radius:4px;padding:2px 6px;font:500 11px/1.3 monospace;display:none;white-space:nowrap;box-shadow:0 4px 12px rgba(0,0,0,0.45);';
      (document.documentElement || document.body).appendChild(highlightEl);
      (document.documentElement || document.body).appendChild(highlightLabel);
    }

    function highlightElement(el) {
      ensureHighlighter();
      if (!el || !el.isConnected || isInternal(el)) {
        highlightEl.style.display = 'none';
        highlightLabel.style.display = 'none';
        return;
      }
      var rect = el.getBoundingClientRect();
      highlightEl.style.display = 'block';
      highlightEl.style.left = rect.left + 'px';
      highlightEl.style.top = rect.top + 'px';
      highlightEl.style.width = Math.max(rect.width, 2) + 'px';
      highlightEl.style.height = Math.max(rect.height, 2) + 'px';

      var tag = el.tagName.toLowerCase();
      var idPart = el.id ? '#' + el.id : '';
      var clsPart = (el.classList && el.classList.length > 0) ? '.' + el.classList[0] : '';
      highlightLabel.textContent = tag + idPart + clsPart + '  ' + Math.round(rect.width) + '×' + Math.round(rect.height);
      highlightLabel.style.display = 'block';
      var topPos = rect.top - 24;
      if (topPos < 4) topPos = Math.min(window.innerHeight - 26, rect.bottom + 4);
      var leftPos = Math.max(4, Math.min(window.innerWidth - 180, rect.left));
      highlightLabel.style.top = topPos + 'px';
      highlightLabel.style.left = leftPos + 'px';
    }

    function clearHighlight() {
      if (highlightEl) highlightEl.style.display = 'none';
      if (highlightLabel) highlightLabel.style.display = 'none';
    }

    function onPickerTap(ev) {
      if (!pickerActive) return;
      var target = ev.target;
      if (isInternal(target)) return;
      ev.preventDefault();
      ev.stopPropagation();
      ev.stopImmediatePropagation();
      if (target && target.nodeType === 1) {
        var nid = getNodeId(target);
        highlightElement(target);
        pickerActive = false;
        postNative('elementPicked', { nodeId: nid });
      }
    }

    if (!window.__prismPickerHooked) {
      window.__prismPickerHooked = true;
      document.addEventListener('click', onPickerTap, true);
    }

    // 5. Debounced MutationObserver for DOM sync
    if (!window.__prismMutationHooked && typeof MutationObserver === 'function') {
      window.__prismMutationHooked = true;
      var mutTimer = null;
      var mo = new MutationObserver(function(mutations) {
        var realMutation = false;
        for (var i = 0; i < mutations.length; i++) {
          var m = mutations[i];
          if (!isInternal(m.target)) {
            realMutation = true;
            break;
          }
        }
        if (!realMutation) return;
        if (mutTimer) clearTimeout(mutTimer);
        mutTimer = setTimeout(function() {
          postNative('domMutated', { ts: Date.now() });
        }, 650);
      });
      if (document.documentElement) {
        mo.observe(document.documentElement, { childList: true, subtree: true, attributes: true });
      }
    }

    function serializeNodeSummary(el, depth, expandedSet) {
      var attrs = {};
      if (el.attributes) {
        for (var i = 0; i < Math.min(el.attributes.length, 16); i++) {
          var a = el.attributes[i];
          if (a.name !== INTERNAL_ATTR) attrs[a.name] = a.value.slice(0, 140);
        }
      }
      var visibleChildren = [];
      for (var c = 0; c < el.children.length; c++) {
        if (!isInternal(el.children[c])) visibleChildren.push(el.children[c]);
      }
      var directText = '';
      for (var n = 0; n < el.childNodes.length; n++) {
        if (el.childNodes[n].nodeType === 3) {
          var t = (el.childNodes[n].nodeValue || '').trim();
          if (t) { directText = t.slice(0, 80); break; }
        }
      }
      var nid = getNodeId(el);
      var classes = [];
      if (el.classList) {
        for (var k = 0; k < Math.min(el.classList.length, 8); k++) classes.push(el.classList[k]);
      }
      return {
        nodeId: nid,
        tagName: el.tagName.toLowerCase(),
        idAttr: el.id || '',
        classes: classes,
        attributes: attrs,
        textPreview: directText,
        childCount: visibleChildren.length,
        depth: depth,
        isExpanded: !!expandedSet[nid],
        hasChildren: visibleChildren.length > 0,
        cssSelector: buildCssSelector(el)
      };
    }

    // Internal API object invoked exclusively via WebView.evaluateJavascript
    window.__prismApi = {
      setPickerActive: function(active) {
        pickerActive = !!active;
        if (!pickerActive) clearHighlight();
        return { active: pickerActive };
      },

      clearHighlight: function() {
        clearHighlight();
        return { ok: true };
      },

      highlightNode: function(nodeId) {
        var el = getElementByIdSafe(nodeId);
        if (el) {
          try { el.scrollIntoView({ block: 'nearest', inline: 'nearest', behavior: 'smooth' }); } catch (_) {}
          highlightElement(el);
          return { ok: true };
        }
        clearHighlight();
        return { ok: false };
      },

      getDomTree: function(expandedIds, searchFilter) {
        var expandedSet = {};
        (expandedIds || []).forEach(function(id) { expandedSet[id] = true; });
        var result = [];
        var maxNodes = 350;
        var root = document.documentElement;
        if (!root) return { nodes: [] };

        // Auto-expand html & body on first open
        var rootId = getNodeId(root);
        if (!expandedIds || expandedIds.length === 0) {
          expandedSet[rootId] = true;
          if (document.body) expandedSet[getNodeId(document.body)] = true;
        }

        var query = (searchFilter || '').trim().toLowerCase();
        if (query.length > 0) {
          var all = document.querySelectorAll('*');
          for (var i = 0; i < all.length && result.length < 150; i++) {
            var el = all[i];
            if (isInternal(el)) continue;
            var tag = el.tagName.toLowerCase();
            var idv = (el.id || '').toLowerCase();
            var clsv = (typeof el.className === 'string' ? el.className : '').toLowerCase();
            if (tag.indexOf(query) >= 0 || idv.indexOf(query) >= 0 || clsv.indexOf(query) >= 0) {
              result.push(serializeNodeSummary(el, 0, expandedSet));
            }
          }
          return { nodes: result, expandedIds: Object.keys(expandedSet) };
        }

        function walk(el, depth) {
          if (!el || isInternal(el) || result.length >= maxNodes) return;
          var summary = serializeNodeSummary(el, depth, expandedSet);
          result.push(summary);
          if (expandedSet[summary.nodeId] && depth < 14) {
            var childLimit = Math.min(el.children.length, 80);
            for (var c = 0; c < childLimit && result.length < maxNodes; c++) {
              walk(el.children[c], depth + 1);
            }
          }
        }
        walk(root, 0);
        return { nodes: result, expandedIds: Object.keys(expandedSet) };
      },

      getElementDetail: function(nodeId) {
        var el = getElementByIdSafe(nodeId);
        if (!el) return null;
        highlightElement(el);
        var attrs = {};
        for (var i = 0; i < el.attributes.length; i++) {
          var a = el.attributes[i];
          if (a.name !== INTERNAL_ATTR) attrs[a.name] = a.value;
        }
        var classes = [];
        for (var k = 0; k < el.classList.length; k++) classes.push(el.classList[k]);
        var crumb = [];
        var p = el;
        while (p && p.nodeType === 1 && crumb.length < 8) {
          var lbl = p.tagName.toLowerCase() + (p.id ? '#' + p.id : (p.classList.length ? '.' + p.classList[0] : ''));
          crumb.unshift({ nodeId: getNodeId(p), label: lbl });
          p = p.parentElement;
        }
        var rect = el.getBoundingClientRect();
        var directText = '';
        if (el.children.length === 0) {
          directText = (el.textContent || '').slice(0, 1000);
        }
        return {
          nodeId: nodeId,
          tagName: el.tagName.toLowerCase(),
          idAttr: el.id || '',
          classes: classes,
          attributes: attrs,
          textContent: directText,
          outerHtml: (el.outerHTML || '').slice(0, 8000),
          cssSelector: buildCssSelector(el),
          breadcrumb: crumb,
          widthPx: Math.round(rect.width * 10) / 10,
          heightPx: Math.round(rect.height * 10) / 10,
          xPx: Math.round(rect.left * 10) / 10,
          yPx: Math.round(rect.top * 10) / 10
        };
      },

      updateAttribute: function(nodeId, attrName, attrValue, remove) {
        var el = getElementByIdSafe(nodeId);
        if (!el || !attrName) return { ok: false, error: 'Element not found' };
        try {
          if (remove) {
            el.removeAttribute(attrName);
          } else {
            el.setAttribute(attrName, attrValue);
          }
          highlightElement(el);
          return { ok: true };
        } catch (e) {
          return { ok: false, error: String(e.message || e) };
        }
      },

      updateTextContent: function(nodeId, newText) {
        var el = getElementByIdSafe(nodeId);
        if (!el) return { ok: false, error: 'Element not found' };
        try {
          el.textContent = newText;
          highlightElement(el);
          return { ok: true };
        } catch (e) {
          return { ok: false, error: String(e.message || e) };
        }
      },

      getCssInspection: function(nodeId) {
        var el = getElementByIdSafe(nodeId);
        if (!el) return null;
        var cs = window.getComputedStyle(el);
        var rect = el.getBoundingClientRect();

        var boxModel = {
          contentWidth: Math.round(rect.width * 10) / 10,
          contentHeight: Math.round(rect.height * 10) / 10,
          paddingTop: cs.paddingTop,
          paddingRight: cs.paddingRight,
          paddingBottom: cs.paddingBottom,
          paddingLeft: cs.paddingLeft,
          borderTop: cs.borderTopWidth,
          borderRight: cs.borderRightWidth,
          borderBottom: cs.borderBottomWidth,
          borderLeft: cs.borderLeftWidth,
          marginTop: cs.marginTop,
          marginRight: cs.marginRight,
          marginBottom: cs.marginBottom,
          marginLeft: cs.marginLeft,
          boxSizing: cs.boxSizing
        };

        var origMap = originalInlineStyles.get(el) || {};
        var inlineStyles = [];
        for (var i = 0; i < el.style.length; i++) {
          var prop = el.style[i];
          inlineStyles.push({
            name: prop,
            value: el.style.getPropertyValue(prop),
            isImportant: el.style.getPropertyPriority(prop) === 'important',
            isLocalOverride: Object.prototype.hasOwnProperty.call(origMap, prop)
          });
        }

        var matchedRules = [];
        var corsRestrictedCount = 0;
        var sheets = document.styleSheets || [];
        for (var s = 0; s < sheets.length; s++) {
          var sheet = sheets[s];
          var rules = null;
          try {
            rules = sheet.cssRules;
          } catch (_) {
            corsRestrictedCount++;
            continue;
          }
          if (!rules) continue;
          var sourceLabel = sheet.href ? sheet.href.split('/').pop().split('?')[0] : '<style>';
          for (var r = 0; r < rules.length && matchedRules.length < 40; r++) {
            var rule = rules[r];
            if (rule.type === 1 && rule.selectorText) {
              var matches = false;
              try { matches = el.matches(rule.selectorText); } catch (_) {}
              if (matches) {
                var props = [];
                for (var p = 0; p < rule.style.length; p++) {
                  var pn = rule.style[p];
                  props.push({
                    name: pn,
                    value: rule.style.getPropertyValue(pn),
                    isImportant: rule.style.getPropertyPriority(pn) === 'important',
                    isLocalOverride: false
                  });
                }
                matchedRules.push({
                  selector: rule.selectorText,
                  source: sourceLabel,
                  properties: props
                });
              }
            }
          }
        }

        var keyProps = [
          'display', 'position', 'top', 'right', 'bottom', 'left', 'z-index',
          'width', 'height', 'min-width', 'max-width', 'min-height', 'max-height',
          'margin', 'padding', 'box-sizing', 'overflow', 'opacity', 'visibility',
          'font-family', 'font-size', 'font-weight', 'line-height', 'letter-spacing', 'text-align', 'color',
          'background-color', 'background-image', 'border', 'border-radius', 'box-shadow',
          'flex-direction', 'flex-wrap', 'justify-content', 'align-items', 'align-content', 'gap', 'flex-grow', 'flex-shrink',
          'grid-template-columns', 'grid-template-rows', 'grid-auto-flow', 'place-items'
        ];
        var computed = {};
        keyProps.forEach(function(k) {
          var v = cs.getPropertyValue(k);
          if (v) computed[k] = v;
        });

        var inherited = {};
        if (el.parentElement) {
          var pcs = window.getComputedStyle(el.parentElement);
          ['color', 'font-family', 'font-size', 'font-weight', 'line-height', 'letter-spacing', 'text-align', 'visibility', 'cursor'].forEach(function(k) {
            var v = cs.getPropertyValue(k);
            if (v && v === pcs.getPropertyValue(k)) {
              inherited[k] = v;
            }
          });
        }

        return {
          nodeId: nodeId,
          selector: buildCssSelector(el),
          boxModel: boxModel,
          inlineStyles: inlineStyles,
          matchedRules: matchedRules,
          computedStyles: computed,
          inheritedStyles: inherited,
          corsRestrictedSheetsCount: corsRestrictedCount,
          localOverrides: origMap
        };
      },

      setCssProperty: function(nodeId, propName, propValue) {
        var el = getElementByIdSafe(nodeId);
        if (!el || !propName) return { ok: false, error: 'Element not found' };
        var cleanProp = propName.trim();
        var origMap = originalInlineStyles.get(el);
        if (!origMap) {
          origMap = {};
          originalInlineStyles.set(el, origMap);
        }
        if (!Object.prototype.hasOwnProperty.call(origMap, cleanProp)) {
          var prevVal = el.style.getPropertyValue(cleanProp);
          origMap[cleanProp] = prevVal ? prevVal : null;
        }
        var cleanVal = (propValue || '').trim();
        if (cleanVal.endsWith('!important')) {
          el.style.setProperty(cleanProp, cleanVal.replace(/!important$/i, '').trim(), 'important');
        } else {
          el.style.setProperty(cleanProp, cleanVal);
        }
        highlightElement(el);
        return { ok: true };
      },

      revertCssProperty: function(nodeId, propName) {
        var el = getElementByIdSafe(nodeId);
        if (!el) return { ok: false };
        var origMap = originalInlineStyles.get(el);
        if (!origMap) return { ok: true };
        if (propName) {
          if (Object.prototype.hasOwnProperty.call(origMap, propName)) {
            var origVal = origMap[propName];
            if (origVal === null) el.style.removeProperty(propName);
            else el.style.setProperty(propName, origVal);
            delete origMap[propName];
          }
        } else {
          Object.keys(origMap).forEach(function(k) {
            var v = origMap[k];
            if (v === null) el.style.removeProperty(k);
            else el.style.setProperty(k, v);
          });
          originalInlineStyles.set(el, {});
        }
        highlightElement(el);
        return { ok: true };
      },

      getPerformanceSnapshot: function() {
        var navEntries = performance.getEntriesByType ? performance.getEntriesByType('navigation') : [];
        var nav = (navEntries && navEntries.length > 0) ? navEntries[0] : null;
        var resEntries = performance.getEntriesByType ? performance.getEntriesByType('resource') : [];
        var resources = [];
        for (var i = 0; i < Math.min(resEntries.length, 120); i++) {
          var r = resEntries[i];
          resources.push({
            name: r.name,
            initiatorType: r.initiatorType || 'other',
            durationMs: Math.round((r.duration || 0) * 10) / 10,
            transferSizeBytes: (typeof r.transferSize === 'number' && r.transferSize > 0) ? r.transferSize : null,
            encodedBodySizeBytes: (typeof r.encodedBodySize === 'number' && r.encodedBodySize > 0) ? r.encodedBodySize : null,
            decodedBodySizeBytes: (typeof r.decodedBodySize === 'number' && r.decodedBodySize > 0) ? r.decodedBodySize : null
          });
        }
        var mem = performance.memory || null;
        return {
          navigationDurationMs: nav && nav.loadEventEnd > 0 ? Math.round((nav.loadEventEnd - nav.startTime) * 10) / 10 : null,
          domContentLoadedMs: nav && nav.domContentLoadedEventEnd > 0 ? Math.round((nav.domContentLoadedEventEnd - nav.startTime) * 10) / 10 : null,
          ttfbMs: nav && nav.responseStart > 0 ? Math.round((nav.responseStart - nav.requestStart) * 10) / 10 : null,
          domInteractiveMs: nav && nav.domInteractive > 0 ? Math.round((nav.domInteractive - nav.startTime) * 10) / 10 : null,
          transferSizeBytes: nav && nav.transferSize > 0 ? nav.transferSize : null,
          lcpMs: lcpSupported && lastLcp !== null ? Math.round(lastLcp * 10) / 10 : null,
          clsScore: clsSupported ? Math.round(clsTotal * 10000) / 10000 : null,
          jsHeapUsedBytes: mem ? mem.usedJSHeapSize : null,
          jsHeapTotalBytes: mem ? mem.totalJSHeapSize : null,
          jsHeapLimitBytes: mem ? mem.jsHeapSizeLimit : null,
          jsErrorCount: jsErrorCount,
          resourceTimings: resources,
          collectedAt: Date.now()
        };
      },

      evalConsole: function(expression) {
        try {
          var res = (0, eval)(expression);
          return { ok: true, output: formatValue(res, 0) };
        } catch (err) {
          return { ok: false, output: formatValue(err, 0) };
        }
      },

      applyViewportMeta: function(widthPx, scale) {
        try {
          var meta = document.querySelector('meta[name="viewport"]');
          if (!meta) {
            meta = document.createElement('meta');
            meta.name = 'viewport';
            (document.head || document.documentElement).appendChild(meta);
          }
          if (!meta.hasAttribute('data-prism-orig-viewport')) {
            meta.setAttribute('data-prism-orig-viewport', meta.getAttribute('content') || '');
          }
          if (widthPx > 0) {
            meta.setAttribute('content', 'width=' + widthPx + ', initial-scale=' + scale);
          } else {
            var orig = meta.getAttribute('data-prism-orig-viewport');
            if (orig) meta.setAttribute('content', orig);
            else meta.setAttribute('content', 'width=device-width, initial-scale=1.0');
          }
          window.dispatchEvent(new Event('resize'));
          return { ok: true };
        } catch (e) {
          return { ok: false, error: String(e) };
        }
      }
    };

    postNative('ready', { href: location.href, ts: Date.now() });
  } catch (bootErr) {
    // Never break host webpage execution
  }
})($safeToken);
        """.trimIndent()
    }
}
