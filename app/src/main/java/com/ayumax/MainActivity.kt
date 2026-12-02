package com.ayumax

import android.annotation.SuppressLint
import android.app.Activity
import android.os.Bundle
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient

class MainActivity : Activity() {

    private lateinit var webView: WebView

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        webView = WebView(this)
        setContentView(webView)

        webView.settings.javaScriptEnabled = true
        webView.settings.domStorageEnabled = true

        webView.webChromeClient = WebChromeClient()
        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView, url: String?) {
                super.onPageFinished(view, url)
                view.evaluateJavascript(KEEP_DELETED_JS, null)
            }
        }

        webView.loadUrl("https://max.ru")
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (webView.canGoBack()) webView.goBack() else super.onBackPressed()
    }

    companion object {
        private const val KEEP_DELETED_JS = """
(function () {
  if (window.__keepDeletedInstalled) return;
  window.__keepDeletedInstalled = true;

  // Если сверстка сайта другая - поправьте этот селектор под реальные элементы сообщений
  var MSG_SELECTOR = '[data-message-id], [data-testid*="message" i], [class*="message" i]';
  var STORE_KEY = 'keepDeletedLog';
  var MAX_LOG = 2000;

  var tracked = new Set();
  var visible = new Set();
  var log = [];
  try { log = JSON.parse(localStorage.getItem(STORE_KEY) || '[]'); } catch (e) { log = []; }
  window.__msgLog = log;

  var saveTimer = null;
  function saveLog() {
    if (saveTimer) return;
    saveTimer = setTimeout(function () {
      saveTimer = null;
      try {
        if (log.length > MAX_LOG) log.splice(0, log.length - MAX_LOG);
        localStorage.setItem(STORE_KEY, JSON.stringify(log));
      } catch (e) {}
    }, 1000);
  }

  var io = new IntersectionObserver(function (entries) {
    entries.forEach(function (en) {
      if (en.isIntersecting) visible.add(en.target); else visible.delete(en.target);
    });
  });

  function textOf(el) {
    return ((el.innerText || el.textContent || '') + '').trim();
  }

  function track(el) {
    if (tracked.has(el)) return;
    if (el.closest && el.closest('[data-deleted-copy]')) return;
    if (el.querySelector(MSG_SELECTOR)) return;      // берем самый вложенный элемент
    var text = textOf(el);
    if (!text) return;
    var rec = { text: text, time: Date.now(), deleted: false };
    tracked.add(el);
    el.__rec = rec;
    log.push(rec);
    io.observe(el);
    saveLog();
  }

  function scan(root) {
    if (!root || root.nodeType !== 1) return;
    if (root.closest && root.closest('[data-deleted-copy]')) return;
    if (root.matches && root.matches(MSG_SELECTOR)) track(root);
    var list = root.querySelectorAll ? root.querySelectorAll(MSG_SELECTOR) : [];
    for (var i = 0; i < list.length; i++) track(list[i]);
  }

  function trackedInside(node) {
    var res = [];
    if (tracked.has(node)) res.push(node);
    if (node.querySelectorAll) {
      var list = node.querySelectorAll(MSG_SELECTOR);
      for (var i = 0; i < list.length; i++) if (tracked.has(list[i])) res.push(list[i]);
    }
    return res;
  }

  function markDeleted(node, parent, next) {
    var clone = node.cloneNode(true);
    clone.setAttribute('data-deleted-copy', '1');
    clone.style.border = '2px solid red';
    clone.style.borderRadius = '8px';
    clone.style.boxSizing = 'border-box';
    var label = document.createElement('div');
    label.textContent = '[Удалено]';
    label.style.color = 'red';
    label.style.fontSize = '12px';
    label.style.fontWeight = 'bold';
    clone.appendChild(label);
    var ref = (next && next.parentNode === parent) ? next : null;
    parent.insertBefore(clone, ref);
  }

  var observer = new MutationObserver(function (records) {
    var pending = [];

    records.forEach(function (r) {
      r.removedNodes.forEach(function (n) {
        if (n.nodeType !== 1 || n.getAttribute('data-deleted-copy')) return;
        var items = trackedInside(n);
        if (items.length) pending.push({ node: n, parent: r.target, next: r.nextSibling, items: items });
      });
    });

    records.forEach(function (r) {
      if (r.type === 'childList') {
        r.addedNodes.forEach(function (n) { scan(n); });
        if (r.target.nodeType === 1) scan(r.target);
      } else if (r.type === 'characterData' && r.target.parentElement) {
        scan(r.target.parentElement);
      }
    });

    var total = 0;
    pending.forEach(function (p) { total += p.items.length; });

    pending.forEach(function (p) {
      p.items.forEach(function (el) { io.unobserve(el); tracked.delete(el); });
      if (total > 3) return;                               // массовая перерисовка / смена чата
      if (p.node.isConnected) return;                      // узел просто переместили
      if (!p.parent || !p.parent.isConnected) return;
      var wasVisible = p.items.some(function (el) { return visible.has(el); });
      if (!wasVisible) return;                             // убран виртуализацией списка при скролле
      p.items.forEach(function (el) { if (el.__rec) el.__rec.deleted = true; });
      markDeleted(p.node, p.parent, p.next);
      saveLog();
    });
  });

  observer.observe(document.body, { childList: true, subtree: true, characterData: true });
  scan(document.body);
})();
"""
    }
}
