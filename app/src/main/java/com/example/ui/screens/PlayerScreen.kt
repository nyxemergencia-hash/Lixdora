package com.example.ui.screens

import android.annotation.SuppressLint
import android.app.Activity
import android.content.pm.ActivityInfo
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Build
import android.os.Message
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import androidx.webkit.WebViewRenderProcess
import androidx.webkit.WebViewRenderProcessClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Hd
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.example.R
import com.example.model.EpisodeItem
import com.example.model.EpisodePlaybackData
import com.example.model.UiState
import com.example.model.VideoServer
import com.example.ui.theme.DeepVioletContainer
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.NeonVioletGlow
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.PlumBorder
import com.example.ui.theme.PlumSurface
import com.example.ui.theme.SoftLavender
import com.example.ui.theme.SuccessMint
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.delay
import java.io.ByteArrayInputStream
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

private val AD_BLOCK_HOST_FRAGMENTS = listOf(
    "llvpn.com",
    "fulahunslack.com",
    "doubleclick.net",
    "googlesyndication.com",
    "googleadservices.com",
    "googletagmanager.com",
    "popads.net",
    "popcash.net",
    "popunder",
    "adsterra",
    "profitablecpmrate",
    "highperformanceformat",
    "effectiveratecpm",
    "topcreativeformat",
    "effectivegatecpm",
    "propellerads",
    "propeller",
    "exoclick",
    "exosrv",
    "juicyads",
    "trafficjunky",
    "trafficstars",
    "ero-advertising",
    "mc.yandex",
    "an.yandex",
    "yandexadexchange",
    "acscdn.com",
    "onclickalgo",
    "onclickperformance",
    "onclkds",
    "oclasrv",
    "realsrv.com",
    "magsrv.com",
    "highcpmgate",
    "tsyndicate.com",
    "hilltopads",
    "monetag",
    "richads",
    "richpush",
    "clickadu",
    "clickaine",
    "ad-maven",
    "admaven",
    "adtng",
    "pushame",
    "pushance",
    "pushground",
    "notix",
    "rollerads",
    "galaksion",
    "evadav",
    "kadam",
    "pemsrv",
    "alwingulio",
    "dolohen",
    "shoukigaigo",
    "glimtoro",
    "betterbanner",
    "bidgear",
    "wpadmngr",
    "madurird",
    "bvtpk",
    "auroracdn",
    "adskeeper",
    "mgid",
    "taboola",
    "outbrain",
    "revcontent",
    "dtscout",
    "detroitchicago",
    "criteo",
    "pubmatic",
    "rubiconproject",
    "openx",
    "adnxs",
    "casalemedia",
    "amazon-adsystem",
    "moatads",
    "scorecardresearch",
    "histats",
    "amung.us",
    "clarity.ms",
    "hotjar",
    "coinzilla",
    "a-ads",
    "bitmedia",
    "adsrvr",
    "adform",
    "adroll",
    "smartadserver",
    "teads",
    "sharethrough",
    "triplelift",
    "spotx",
    "springserve",
    "bidswitch",
    "indexww",
    "tapad",
    "adblade",
    "zergnet",
    "revrtb",
    "rtbhouse",
    "adtrue",
    "doodad",
    "glizauvo",
    "thaudray",
    "choupse",
    "upskittyan",
    "mondiad",
    "trafficnomads",
    "pubfuture",
    "adspyglass",
    "pushengage",
    "izooto",
    "onesignal",
    "gravitec",
    "sendpulse",
    "webpushs",
    "pushwoosh",
    "aimtell",
    "wonderpush",
    "cleverpush",
    "pushcrew",
    "foxpush",
    "pushnami",
    "lospollos",
    "los-pollos",
    "crakrevenue",
    "chaturbate",
    "stripchat",
    "bongacams",
    "livejasmin",
    "cam4",
    "1xbet",
    "bet365",
    "melbet",
    "mostbet",
    "pinup",
    "pin-up",
    "vulkan"
)

private val KNOWN_PLAYER_HOST_FRAGMENTS = listOf(
    "primeload",
    "do7go",
    "playmogo",
    "dood",
    "ds2play",
    "d000d",
    "bysefujedu",
    "filemoon",
    "moonplayer",
    "voe",
    "streamwish",
    "vidhide",
    "streamtape",
    "mixdrop",
    "upstream",
    "uqload",
    "lulustream",
    "luluvdo",
    "vidguard",
    "myvidplay",
    "hglink",
    "doramasflix"
)

private val SAFE_MEDIA_EXTENSIONS = listOf(
    ".m3u8", ".mp4", ".ts", ".m4s", ".webm", ".vtt", ".srt", ".aac", ".mp3", ".key", ".woff", ".woff2", ".ttf"
)

private val AD_URL_PATH_FRAGMENTS = listOf(
    "/popunder",
    "/pop.js",
    "/pu.js",
    "pop-up.js",
    "popup.js",
    "pop.min.js",
    "/vast.xml",
    "/vast/",
    "vpaid",
    "pagead/",
    "adserver",
    "prebid",
    "/ads/",
    "/adv/",
    "floating-ad",
    "sticky-ad",
    "click.php",
    "out.php",
    "go.php",
    "redirect.php",
    "/aclib",
    "/pfe/current/",
    "ntfc.php",
    "apu.php",
    "tag.min.js",
    "inpage",
    "in-page",
    "/vignette",
    "/interstitial",
    "/ipp.js",
    "/push.js"
)

private val PLAYER_SUBFRAME_PATHS = listOf(
    "/e/", "/embed", "/player", "/v/", "/f/", "/watch"
)

private val AD_SHIELD_JS = """
(function() {
  if (window.__lixAdShieldInstalled) return;
  window.__lixAdShieldInstalled = true;

  var dummyWin = {
    closed: true,
    focus: function() {},
    blur: function() {},
    close: function() {},
    location: {}
  };
  try {
    Object.defineProperty(window, 'open', {
      value: function() { return dummyWin; },
      writable: false,
      configurable: true
    });
  } catch (e) {
    try { window.open = function() { return dummyWin; }; } catch (e2) {}
  }
  try { window.alert = function() {}; } catch (e) {}
  try { window.confirm = function() { return false; }; } catch (e) {}
  try { window.prompt = function() { return null; }; } catch (e) {}
  try { window.showModalDialog = function() { return null; }; } catch (e) {}
  try {
    if (window.Notification) {
      window.Notification.requestPermission = function() { return Promise.resolve('denied'); };
    }
  } catch (e) {}
  try {
    if (navigator && navigator.serviceWorker) {
      navigator.serviceWorker.register = function() { return Promise.reject(new Error('blocked')); };
    }
  } catch (e) {}

  function injectStyle(doc) {
    if (!doc || doc.getElementById('lix-ad-shield-css')) return;
    var target = doc.head || doc.documentElement;
    if (!target) return;
    var st = doc.createElement('style');
    st.id = 'lix-ad-shield-css';
    st.textContent = [
      '#sf-overlay, .sf-overlay, #dontfoid, [id*="dontfoid"],',
      'ins.adsbygoogle, ins[class*="ad"], ins[id*="ad"],',
      '[id*="ad-overlay"], [class*="ad-overlay"], [id*="ad_overlay"], [class*="ad_overlay"],',
      '[class*="floating-ad"], [class*="sticky-ad"], [class*="ad-banner"],',
      '[class*="popup-ad"], [id*="popup-ad"], [class*="pop-ad"],',
      '[class*="inpage"], [id*="inpage"], [class*="ipp-"], [id*="ipp-"],',
      '[id*="mgid"], [class*="mgid"], [id*="adskeeper"], [class*="adskeeper"],',
      'a[target="_blank"][style*="fixed"], a[target="_blank"][style*="absolute"],',
      'iframe[src*="doubleclick"], iframe[src*="adsterra"], iframe[src*="exoclick"],',
      'iframe[src*="popads"], iframe[src*="juicyads"], iframe[src*="tsyndicate"],',
      'iframe[src*="monetag"], iframe[src*="hilltopads"], iframe[src*="clickadu"] {',
      '  display: none !important;',
      '  visibility: hidden !important;',
      '  pointer-events: none !important;',
      '  opacity: 0 !important;',
      '  width: 0 !important;',
      '  height: 0 !important;',
      '}'
    ].join('\n');
    target.appendChild(st);
  }

  function hasExplicitAdMarker(sig) {
    return (
      sig.indexOf('ad-') !== -1 ||
      sig.indexOf('-ad') !== -1 ||
      sig.indexOf('ads') !== -1 ||
      sig.indexOf('popup') !== -1 ||
      sig.indexOf('banner') !== -1 ||
      sig.indexOf('inpage') !== -1 ||
      sig.indexOf('ipp') !== -1 ||
      sig.indexOf('notif') !== -1 ||
      sig.indexOf('dontfoid') !== -1
    );
  }

  function isPlayerUiElement(el) {
    if (!el || el.nodeType !== 1) return false;
    if (el.id === 'lix-frame' || el.tagName === 'VIDEO' || el.tagName === 'SOURCE') return true;
    try {
      if (el.querySelector && el.querySelector('video, source, #lix-frame')) return true;
    } catch (e) {}
    var cur = el;
    for (var depth = 0; cur && depth < 8; depth++) {
      var sig = ((cur.className && typeof cur.className === 'string' ? cur.className : '') + ' ' + (cur.id || '')).toLowerCase();
      if (hasExplicitAdMarker(sig)) return false;
      if (
        sig.indexOf('vjs-') !== -1 ||
        sig.indexOf('video-js') !== -1 ||
        sig.indexOf('jw-') !== -1 ||
        sig.indexOf('jwplayer') !== -1 ||
        sig.indexOf('plyr') !== -1 ||
        sig.indexOf('art-') !== -1 ||
        sig.indexOf('dplayer') !== -1 ||
        sig.indexOf('clappr') !== -1 ||
        sig.indexOf('shaka-') !== -1 ||
        sig.indexOf('fluid_') !== -1 ||
        sig.indexOf('subtitle') !== -1 ||
        sig.indexOf('caption') !== -1 ||
        sig.indexOf('quality') !== -1 ||
        sig.indexOf('control') !== -1 ||
        sig.indexOf('lix-frame') !== -1
      ) {
        return true;
      }
      cur = cur.parentElement;
    }
    return false;
  }

  function isAdHref(href) {
    if (!href) return false;
    var lower = href.toLowerCase();
    return (
      lower.indexOf('doubleclick') !== -1 ||
      lower.indexOf('adsterra') !== -1 ||
      lower.indexOf('popads') !== -1 ||
      lower.indexOf('popcash') !== -1 ||
      lower.indexOf('exoclick') !== -1 ||
      lower.indexOf('juicyads') !== -1 ||
      lower.indexOf('tsyndicate') !== -1 ||
      lower.indexOf('monetag') !== -1 ||
      lower.indexOf('propeller') !== -1 ||
      lower.indexOf('hilltopads') !== -1 ||
      lower.indexOf('clickadu') !== -1 ||
      lower.indexOf('adskeeper') !== -1 ||
      lower.indexOf('mgid') !== -1 ||
      lower.indexOf('1xbet') !== -1 ||
      lower.indexOf('bet365') !== -1 ||
      lower.indexOf('profitablecpmrate') !== -1 ||
      lower.indexOf('highperformanceformat') !== -1 ||
      lower.indexOf('out.php') !== -1 ||
      lower.indexOf('click.php') !== -1 ||
      lower.indexOf('redirect') !== -1
    );
  }

  function hasPushCardText(root) {
    if (!root) return false;
    var raw = '';
    try { raw = (root.textContent || '').trim().toLowerCase(); } catch (e) {}
    if (!raw || raw.length > 600) return false;
    return (
      raw.indexOf('video is ready') !== -1 ||
      raw.indexOf('tap here to play') !== -1 ||
      raw.indexOf('click here to play') !== -1 ||
      raw.indexOf('watch now') !== -1 ||
      raw.indexOf('tap to continue') !== -1 ||
      raw.indexOf('allow notifications') !== -1 ||
      raw.indexOf('click allow') !== -1 ||
      raw.indexOf('install now') !== -1 ||
      raw.indexOf('download now') !== -1 ||
      raw === 'open' ||
      raw.indexOf('open×') !== -1 ||
      raw.indexOf('×open') !== -1
    );
  }

  function inspectCandidateElement(el, vw, vh) {
    if (!el || el.nodeType !== 1 || !el.isConnected || isPlayerUiElement(el)) return;

    if (el.shadowRoot && hasPushCardText(el.shadowRoot)) {
      el.remove();
      return;
    }

    if (hasPushCardText(el)) {
      el.remove();
      return;
    }

    if (el.tagName === 'IFRAME') {
      var fsrc = (el.getAttribute('src') || '').trim();
      if (fsrc === '' || fsrc === 'about:blank' || isAdHref(fsrc)) {
        el.remove();
        return;
      }
    }

    var st;
    try { st = window.getComputedStyle(el); } catch (e) { return; }
    var pos = st.position;
    if (pos !== 'fixed' && pos !== 'sticky' && pos !== 'absolute') return;

    var z = parseInt(st.zIndex, 10);
    if (isNaN(z)) z = 0;
    var rect = el.getBoundingClientRect();
    if (rect.width < 12 || rect.height < 12) return;

    // 1) Non-player floating shadow host appended over player
    if (el.shadowRoot && (pos === 'fixed' || z >= 100)) {
      el.remove();
      return;
    }

    // 2) Transparent click-hijack overlay covering player area
    var txtLen = (el.textContent || '').trim().length;
    var isTransparent = st.opacity === '0' || (
      (st.backgroundColor === 'rgba(0, 0, 0, 0)' || st.backgroundColor === 'transparent') &&
      txtLen === 0
    );
    if (isTransparent && z >= 10 && rect.width >= vw * 0.45 && rect.height >= vh * 0.45) {
      el.remove();
      return;
    }

    // 3) Small floating popup / In-Page Push cards (with button, link, close icon, img or iframe)
    var hasAdTag = !!(el.querySelector && el.querySelector('ins, a[target="_blank"], iframe[src=""], iframe:not([src])'));
    var isSmallFloating = (pos === 'fixed' || pos === 'sticky' || z >= 200) &&
      rect.width <= vw * 0.96 &&
      rect.height <= vh * 0.85 &&
      (z >= 50 || hasAdTag || (el.tagName === 'A' && el.getAttribute('target') === '_blank'));
    if (isSmallFloating) {
      var linksOut = el.tagName === 'A' && el.getAttribute('target') === '_blank';
      var hasAdLink = false;
      if (!linksOut && el.querySelectorAll) {
        var anchors = el.querySelectorAll('a[href]');
        for (var ai = 0; ai < anchors.length; ai++) {
          var href = anchors[ai].getAttribute('href') || '';
          if (anchors[ai].getAttribute('target') === '_blank' || isAdHref(href)) {
            hasAdLink = true;
            break;
          }
        }
      }
      var hasInteractivePopupUi = !!(el.querySelector && el.querySelector('button, [role="button"], img, iframe, svg'));
      if (linksOut || hasAdLink || hasAdTag || (z >= 200 && hasInteractivePopupUi)) {
        el.remove();
      }
    }
  }

  var lastFullScanMs = 0;

  function purgeBatch(nodes, forceFullScan) {
    try { injectStyle(document); } catch (e) {}
    var now = Date.now();
    var runFullScan = !!forceFullScan || (now - lastFullScanMs >= 1200);
    if (runFullScan) {
      lastFullScanMs = now;
      try {
        var vids = document.querySelectorAll('video');
        for (var vi = 0; vi < vids.length; vi++) {
          vids[vi].playsInline = true;
          vids[vi].setAttribute('playsinline', '');
        }
      } catch (e) {}

      try {
        var directBad = document.querySelectorAll(
          '#sf-overlay, .sf-overlay, #dontfoid, [id*="dontfoid"], ins, [class*="ad-banner"], [id*="ad-overlay"], [class*="ad-overlay"], [class*="floating-ad"], [class*="sticky-ad"], [class*="popup-ad"], [id*="popup-ad"], a[target="_blank"][style*="fixed"], a[target="_blank"][style*="absolute"]'
        );
        for (var i = 0; i < directBad.length; i++) {
          if (!isPlayerUiElement(directBad[i])) directBad[i].remove();
        }
      } catch (e) {}
    }

    var vw = window.innerWidth || 360;
    var vh = window.innerHeight || 220;
    if (runFullScan) {
      var body = document.body;
      if (body && body.children) {
        for (var bi = 0; bi < body.children.length; bi++) {
          inspectCandidateElement(body.children[bi], vw, vh);
        }
      }
      var docEl = document.documentElement;
      if (docEl && docEl.children) {
        for (var di = 0; di < docEl.children.length; di++) {
          var child = docEl.children[di];
          if (child !== body && child.tagName !== 'HEAD') {
            inspectCandidateElement(child, vw, vh);
          }
        }
      }
    }
    if (nodes) {
      var limit = Math.min(nodes.length, 16);
      for (var ni = 0; ni < limit; ni++) {
        inspectCandidateElement(nodes[ni], vw, vh);
      }
    }
  }

  // Force closed Shadow DOMs open and inspect throttled so In-Page Push cards cannot hide inside Shadow DOM
  try {
    var origAttachShadow = Element.prototype.attachShadow;
    if (origAttachShadow) {
      Element.prototype.attachShadow = function(init) {
        var nextInit = { mode: 'open' };
        if (init && init.delegatesFocus) nextInit.delegatesFocus = true;
        var sr = origAttachShadow.call(this, nextInit);
        var host = this;
        try {
          if (!isPlayerUiElement(host)) {
            var srTimer = null;
            var checkSr = function() {
              srTimer = null;
              if (!host.isConnected || isPlayerUiElement(host)) return;
              var vw = window.innerWidth || 360;
              var vh = window.innerHeight || 220;
              if (hasPushCardText(sr)) {
                host.remove();
              } else {
                inspectCandidateElement(host, vw, vh);
              }
            };
            var scheduleSrCheck = function() {
              if (srTimer) return;
              srTimer = setTimeout(checkSr, 150);
            };
            setTimeout(checkSr, 60);
            var smo = new MutationObserver(scheduleSrCheck);
            smo.observe(sr, { childList: true, subtree: true });
          }
        } catch (e) {}
        return sr;
      };
    }
  } catch (e) {}

  document.addEventListener('click', function(e) {
    try {
      var target = e.target;
      var anchor = target && target.closest ? target.closest('a') : null;
      if (anchor && !isPlayerUiElement(anchor)) {
        var tgt = (anchor.getAttribute('target') || '').toLowerCase();
        var href = anchor.getAttribute('href') || '';
        var isExternal = false;
        if (href.indexOf('http') === 0) {
          try {
            var u = new URL(href);
            if (u.host && u.host !== window.location.host) isExternal = true;
          } catch (err) {}
        }
        if (tgt === '_blank' || isAdHref(href) || isExternal) {
          e.preventDefault();
          e.stopPropagation();
          var card = anchor.closest('[style*="fixed"], [style*="absolute"], div');
          if (card && card !== document.body && !isPlayerUiElement(card)) {
            var cst = window.getComputedStyle(card);
            if (cst.position === 'fixed' || cst.position === 'absolute') {
              card.remove();
            }
          }
        }
      }
    } catch (err) {}
  }, true);

  var pendingNodes = [];
  var throttleTimer = null;
  function schedulePurge(extraNodes, forceFullScan) {
    if (extraNodes) {
      for (var i = 0; i < extraNodes.length; i++) {
        var n = extraNodes[i];
        if (!n || n.nodeType !== 1) continue;
        var tag = n.tagName;
        if (tag === 'SCRIPT' || tag === 'STYLE' || tag === 'LINK' || tag === 'META' || tag === 'SOURCE' || tag === 'TRACK') continue;
        if (pendingNodes.length < 24) {
          pendingNodes.push(n);
        }
      }
    }
    if (throttleTimer) return;
    throttleTimer = setTimeout(function() {
      throttleTimer = null;
      var batch = pendingNodes;
      pendingNodes = [];
      purgeBatch(batch, !!forceFullScan);
    }, 220);
  }

  try { injectStyle(document); } catch (e) {}
  document.addEventListener('DOMContentLoaded', function() { schedulePurge(null, true); });
  window.addEventListener('load', function() { schedulePurge(null, true); });

  try {
    var mo = new MutationObserver(function(mutations) {
      var added = [];
      for (var m = 0; m < mutations.length; m++) {
        var list = mutations[m].addedNodes;
        for (var j = 0; j < list.length; j++) {
          if (list[j].nodeType === 1) added.push(list[j]);
        }
      }
      if (added.length > 0) schedulePurge(added, false);
    });
    mo.observe(document.documentElement || document, { childList: true, subtree: true });
  } catch (e) {}
})();
""".trimIndent()

internal fun resolvePreferredServerIndex(
    servers: List<VideoServer>,
    preferredAudio: String
): Int {
    if (servers.isEmpty()) return 0
    val matchIdx = if (preferredAudio == "lat") {
        servers.indexOfFirst { it.isSpanish }
    } else {
        servers.indexOfFirst { !it.isSpanish }
    }
    return if (matchIdx >= 0) matchIdx else 0
}

private const val VERDICT_NEUTRAL = 0
private const val VERDICT_ALLOW_PLAYER = 1
private const val VERDICT_BLOCK_AD = 2

private val hostVerdictCache = ConcurrentHashMap<String, Int>()

private fun classifyHost(rawHost: String?): Int {
    val host = rawHost?.lowercase(Locale.US)?.takeIf { it.isNotEmpty() } ?: return VERDICT_NEUTRAL
    hostVerdictCache[host]?.let { return it }
    val verdict = when {
        KNOWN_PLAYER_HOST_FRAGMENTS.any { host.contains(it) } -> VERDICT_ALLOW_PLAYER
        AD_BLOCK_HOST_FRAGMENTS.any { host.contains(it) } -> VERDICT_BLOCK_AD
        else -> VERDICT_NEUTRAL
    }
    if (hostVerdictCache.size >= 256) {
        hostVerdictCache.clear()
    }
    hostVerdictCache[host] = verdict
    return verdict
}

private fun isSameBaseDomain(hostA: String?, hostB: String?): Boolean {
    val a = hostA?.lowercase(Locale.US)?.trim().orEmpty()
    val b = hostB?.lowercase(Locale.US)?.trim().orEmpty()
    if (a.isBlank() || b.isBlank()) return false
    if (a == b) return true
    val partsA = a.split(".")
    val partsB = b.split(".")
    if (partsA.size < 2 || partsB.size < 2) return false
    val rootA = "${partsA[partsA.size - 2]}.${partsA.last()}"
    val rootB = "${partsB[partsB.size - 2]}.${partsB.last()}"
    return rootA == rootB
}

internal fun shouldBlockAdRequest(
    urlString: String,
    host: String?,
    encodedPath: String?,
    isForMainFrame: Boolean,
    acceptHeader: String?,
    serverHost: String?
): Boolean {
    val verdict = classifyHost(host)
    if (verdict == VERDICT_BLOCK_AD) return true

    val lowerUrl = urlString.lowercase(Locale.US)
    val lowerPath = encodedPath?.lowercase(Locale.US).orEmpty()
    val isSafeMedia = SAFE_MEDIA_EXTENSIONS.any { lowerPath.endsWith(it) }

    if (!isSafeMedia && AD_URL_PATH_FRAGMENTS.any { lowerUrl.contains(it) }) {
        return true
    }

    // Block external HTML sub-iframes from unknown third-party hosts (common floating ad popups)
    if (!isForMainFrame && acceptHeader?.contains("text/html", ignoreCase = true) == true) {
        if (verdict != VERDICT_ALLOW_PLAYER && !isSameBaseDomain(host, serverHost)) {
            val looksLikeEmbed = PLAYER_SUBFRAME_PATHS.any { lowerPath.contains(it) }
            if (!looksLikeEmbed) {
                return true
            }
        }
    }
    return false
}

@Composable
fun PlayerScreen(
    doramaSlug: String,
    doramaTitle: String,
    posterUrl: String,
    episodeSlug: String,
    episodeTitle: String,
    seasonNumber: Int,
    episodeNumber: Int,
    preferredAudio: String = "sub",
    playbackState: UiState<EpisodePlaybackData>,
    onLoadPlayback: () -> Unit,
    onNavigateEpisode: (EpisodeItem) -> Unit,
    onSaveProgress: (positionMs: Long, durationMs: Long) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity

    var manualServerOverride by remember(episodeSlug) { mutableStateOf<Int?>(null) }
    var reloadNonce by remember(episodeSlug) { mutableIntStateOf(0) }
    var isFullscreen by remember { mutableStateOf(false) }
    var showFullscreenOverlay by remember { mutableStateOf(false) }
    var overlayInteractionTick by remember { mutableIntStateOf(0) }
    var showServerPicker by remember { mutableStateOf(false) }

    val effectivePlaybackState: UiState<EpisodePlaybackData> = when (playbackState) {
        is UiState.Success -> {
            if (playbackState.data.episodeSlug == episodeSlug) playbackState else UiState.Loading
        }
        else -> playbackState
    }
    val currentEpisodeData = (effectivePlaybackState as? UiState.Success)?.data
    val currentServers = currentEpisodeData?.servers.orEmpty()
    val autoServerIdx = remember(currentServers, preferredAudio) {
        resolvePreferredServerIndex(currentServers, preferredAudio)
    }
    val selectedServerIdx = manualServerOverride?.takeIf { it in currentServers.indices } ?: autoServerIdx

    var pageProgress by remember(episodeSlug, selectedServerIdx, reloadNonce) { mutableIntStateOf(0) }
    var hasWebError by remember(episodeSlug, selectedServerIdx, reloadNonce) { mutableStateOf(false) }
    var currentPosSec by remember(episodeSlug) { mutableFloatStateOf(0f) }
    var durationSec by remember(episodeSlug) { mutableFloatStateOf(0f) }

    var webViewRef by remember(episodeSlug) { mutableStateOf<WebView?>(null) }
    var customFullscreenView by remember(episodeSlug) { mutableStateOf<View?>(null) }
    var customFullscreenCallback by remember(episodeSlug) {
        mutableStateOf<WebChromeClient.CustomViewCallback?>(null)
    }
    var isLifecycleActive by remember { mutableStateOf(true) }

    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) {
        isLifecycleActive = false
        runCatching {
            webViewRef?.takeIf { it.tag != "DESTROYED_WEBVIEW" }?.onPause()
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        isLifecycleActive = true
        runCatching {
            webViewRef?.takeIf { it.tag != "DESTROYED_WEBVIEW" }?.onResume()
        }
    }

    LaunchedEffect(episodeSlug) {
        onLoadPlayback()
        onSaveProgress(5_000L, 2_400_000L)
    }

    fun runVideoJs(jsBody: String, onResult: ((String) -> Unit)? = null) {
        val wv = webViewRef ?: return
        if (wv.tag == "DESTROYED_WEBVIEW") return
        val wrapped = """
            (function() {
              function findVideo(doc) {
                if (!doc) return null;
                var v = doc.querySelector('video');
                if (v) return v;
                var frames = doc.querySelectorAll('iframe');
                for (var i = 0; i < frames.length; i++) {
                  try {
                    var inner = findVideo(frames[i].contentDocument || frames[i].contentWindow.document);
                    if (inner) return inner;
                  } catch (e) {}
                }
                return null;
              }
              var video = findVideo(document);
              if (video) {
                $jsBody
              }
              return '';
            })();
        """.trimIndent()
        runCatching {
            wv.evaluateJavascript(wrapped) { raw ->
                onResult?.invoke(raw.orEmpty())
            }
        }
    }

    // Lightweight periodic progress sync (every 15s) without driving any UI slider
    LaunchedEffect(episodeSlug, webViewRef, selectedServerIdx, reloadNonce, isLifecycleActive) {
        if (!isLifecycleActive) return@LaunchedEffect
        var lastReportedPos = -1f
        while (true) {
            delay(15_000L)
            val wv = webViewRef ?: continue
            if (wv.tag == "DESTROYED_WEBVIEW") continue
            runCatching {
                wv.evaluateJavascript(
                    """
                    (function() {
                      function findVideo(doc) {
                        if (!doc) return null;
                        var v = doc.querySelector('video');
                        if (v) return v;
                        var frames = doc.querySelectorAll('iframe');
                        for (var i = 0; i < frames.length; i++) {
                          try {
                            var inner = findVideo(frames[i].contentDocument || frames[i].contentWindow.document);
                            if (inner) return inner;
                          } catch (e) {}
                        }
                        return null;
                      }
                      var video = findVideo(document);
                      if (!video) return '';
                      return (video.currentTime || 0).toFixed(1) + '|' + (video.duration || 0).toFixed(1) + '|' + (video.paused ? '1' : '0');
                    })();
                    """.trimIndent()
                ) { raw ->
                    val cleaned = raw?.trim('"')?.trim().orEmpty()
                    val parts = cleaned.split("|")
                    if (parts.size >= 2) {
                        val pos = parts[0].toFloatOrNull()
                        val dur = parts[1].toFloatOrNull()
                        if (pos != null && pos >= 0f) currentPosSec = pos
                        if (dur != null && dur > 0f && !dur.isNaN()) durationSec = dur
                        if (pos != null && dur != null && dur > 0f && kotlin.math.abs(pos - lastReportedPos) >= 12f) {
                            lastReportedPos = pos
                            onSaveProgress((pos * 1000f).toLong(), (dur * 1000f).toLong())
                        }
                    }
                }
            }
        }
    }

    DisposableEffect(episodeSlug) {
        onDispose {
            runCatching { customFullscreenCallback?.onCustomViewHidden() }
            customFullscreenCallback = null
            customFullscreenView = null
            webViewRef = null
            if (currentPosSec > 0f && durationSec > 0f) {
                onSaveProgress((currentPosSec * 1000f).toLong(), (durationSec * 1000f).toLong())
            }
        }
    }

    // Toggle system bars and orientation safely when entering/leaving fullscreen
    DisposableEffect(isFullscreen) {
        if (activity != null && !activity.isFinishing && !activity.isDestroyed) {
            runCatching {
                val window = activity.window
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                if (isFullscreen) {
                    activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                    controller.systemBarsBehavior =
                        WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    controller.hide(WindowInsetsCompat.Type.systemBars())
                } else {
                    activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                    controller.show(WindowInsetsCompat.Type.systemBars())
                }
            }
        }
        onDispose {
            if (activity != null && isFullscreen && !activity.isDestroyed) {
                runCatching {
                    activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                    val controller = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
                    controller.show(WindowInsetsCompat.Type.systemBars())
                }
            }
        }
    }

    BackHandler {
        when {
            showServerPicker -> showServerPicker = false
            customFullscreenView != null -> {
                runCatching { customFullscreenCallback?.onCustomViewHidden() }
                customFullscreenCallback = null
                customFullscreenView = null
                isFullscreen = false
            }
            isFullscreen -> isFullscreen = false
            else -> onBack()
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
    ) {
        val isHorizontalLayout = isFullscreen || (maxWidth > maxHeight && maxWidth >= 560.dp)

        LaunchedEffect(isHorizontalLayout) {
            // Always start horizontal/fullscreen unobstructed so controls never block the drama
            showFullscreenOverlay = false
        }

        LaunchedEffect(showFullscreenOverlay, showServerPicker, overlayInteractionTick, isHorizontalLayout) {
            if (isHorizontalLayout && showFullscreenOverlay && !showServerPicker) {
                delay(4_000L)
                showFullscreenOverlay = false
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (isHorizontalLayout) Modifier
                    else Modifier.statusBarsPadding().navigationBarsPadding()
                )
        ) {
            if (!isHorizontalLayout) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("player_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Volver",
                            tint = Color.White
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = doramaTitle,
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Temp $seasonNumber • Episodio $episodeNumber",
                            style = MaterialTheme.typography.bodySmall,
                            color = NeonVioletGlow,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = DeepVioletContainer,
                        border = BorderStroke(1.dp, ElectricViolet.copy(alpha = 0.5f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = null,
                                tint = SuccessMint,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.ad_free_badge),
                                style = MaterialTheme.typography.labelSmall,
                                color = SoftLavender
                            )
                        }
                    }
                }
            }

            // Video viewport
            Box(
                modifier = if (isHorizontalLayout) {
                    Modifier
                        .fillMaxSize()
                        .background(Color.Black)
                } else {
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .background(Color.Black)
                }
            ) {
                when (effectivePlaybackState) {
                    is UiState.Loading -> {
                        Column(
                            modifier = Modifier.align(Alignment.Center),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            CircularProgressIndicator(color = ElectricViolet)
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "Conectando servidor sin anuncios…",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }

                    is UiState.Error -> {
                        Column(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = effectivePlaybackState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Button(
                                onClick = onLoadPlayback,
                                colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                                modifier = Modifier.testTag("player_error_retry_button")
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.retry))
                            }
                        }
                    }

                    is UiState.Success -> {
                        val data = effectivePlaybackState.data
                        val servers = data.servers
                        val activeServer = servers.getOrNull(selectedServerIdx)

                        if (activeServer == null) {
                            Column(
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "Este capítulo aún no tiene servidores disponibles por ahora.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Button(
                                    onClick = onLoadPlayback,
                                    colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet)
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Verificar de nuevo")
                                }
                            }
                        } else {
                            AdFreeWebPlayerBox(
                                episodeSlug = episodeSlug,
                                server = activeServer,
                                reloadNonce = reloadNonce,
                                isLifecycleActive = isLifecycleActive,
                                onProgressChanged = { pct -> pageProgress = pct },
                                onLoadError = { hasWebError = true },
                                onWebViewReady = { webViewRef = it },
                                onCustomViewChanged = { view, callback ->
                                    if (view == null && customFullscreenView != null) {
                                        runCatching { customFullscreenCallback?.onCustomViewHidden() }
                                    }
                                    customFullscreenView = view
                                    customFullscreenCallback = callback
                                    isFullscreen = view != null
                                }
                            )

                            val fsView = customFullscreenView
                            if (fsView != null) {
                                key(fsView) {
                                    AndroidView(
                                        factory = {
                                            (fsView.parent as? ViewGroup)?.removeView(fsView)
                                            fsView
                                        },
                                        onRelease = { released ->
                                            (released.parent as? ViewGroup)?.removeView(released)
                                        },
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }

                            if (pageProgress in 1..95) {
                                LinearProgressIndicator(
                                    progress = { pageProgress / 100f },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .align(Alignment.BottomCenter)
                                        .height(3.dp),
                                    color = ElectricViolet,
                                    trackColor = Color.Transparent
                                )
                            }

                            if (hasWebError) {
                                Surface(
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .padding(16.dp),
                                    shape = RoundedCornerShape(14.dp),
                                    color = ObsidianBlack.copy(alpha = 0.88f),
                                    border = BorderStroke(1.dp, ElectricViolet)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = "Este servidor tardó o falló al cargar.",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = Color.White
                                        )
                                        Spacer(modifier = Modifier.height(10.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            if (servers.isNotEmpty()) {
                                                Button(
                                                    onClick = { showServerPicker = true },
                                                    colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet)
                                                ) {
                                                    Icon(Icons.Rounded.SwapHoriz, contentDescription = null)
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text("Cambiar servidor")
                                                }
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    hasWebError = false
                                                    reloadNonce++
                                                },
                                                border = BorderStroke(1.dp, PlumBorder)
                                            ) {
                                                Text("Reintentar", color = SoftLavender)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Vertical mode: single small fullscreen expand button
                        if (!isHorizontalLayout) {
                            Surface(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(10.dp)
                                    .size(38.dp),
                                shape = CircleShape,
                                color = ObsidianBlack.copy(alpha = 0.65f),
                                border = BorderStroke(1.dp, PlumBorder.copy(alpha = 0.55f))
                            ) {
                                IconButton(
                                    onClick = { isFullscreen = true },
                                    modifier = Modifier.testTag("player_fullscreen_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Fullscreen,
                                        contentDescription = "Pantalla completa",
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        } else {
                            // Horizontal mode: unobtrusive corner toggle pill when controls are hidden
                            if (!showFullscreenOverlay) {
                                Surface(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .statusBarsPadding()
                                        .padding(10.dp)
                                        .size(36.dp),
                                    shape = CircleShape,
                                    color = ObsidianBlack.copy(alpha = 0.42f),
                                    border = BorderStroke(1.dp, PlumBorder.copy(alpha = 0.4f))
                                ) {
                                    IconButton(
                                        onClick = {
                                            showFullscreenOverlay = true
                                            overlayInteractionTick++
                                        },
                                        modifier = Modifier.testTag("player_show_controls_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Tune,
                                            contentDescription = "Mostrar controles",
                                            tint = Color.White.copy(alpha = 0.9f),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }

                            // Horizontal auto-hiding compact controls overlay (does not clutter when closed)
                            androidx.compose.animation.AnimatedVisibility(
                                visible = showFullscreenOverlay && !showServerPicker,
                                enter = fadeIn(),
                                exit = fadeOut(),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                Box(modifier = Modifier.fillMaxSize()) {
                                    // Slim floating top bar only (never overlaps server's own bottom video controls)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .align(Alignment.TopCenter)
                                            .statusBarsPadding()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Surface(
                                            modifier = Modifier.weight(1f, fill = false),
                                            shape = CircleShape,
                                            color = ObsidianBlack.copy(alpha = 0.76f),
                                            border = BorderStroke(1.dp, PlumBorder.copy(alpha = 0.65f))
                                        ) {
                                            Text(
                                                text = "$doramaTitle • ${seasonNumber}x$episodeNumber",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = Color.White,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                            )
                                        }

                                        Spacer(modifier = Modifier.width(8.dp))

                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Surface(
                                                modifier = Modifier
                                                    .clickable {
                                                        overlayInteractionTick++
                                                        runVideoJs("video.currentTime = Math.min((video.duration || 99999), video.currentTime + 85);")
                                                    }
                                                    .testTag("player_fullscreen_skip_intro_button"),
                                                shape = CircleShape,
                                                color = ObsidianBlack.copy(alpha = 0.78f),
                                                border = BorderStroke(1.dp, NeonVioletGlow.copy(alpha = 0.65f))
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.FastForward,
                                                        contentDescription = "Omitir intro",
                                                        tint = SoftLavender,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text(
                                                        text = "Intro",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = Color.White
                                                    )
                                                }
                                            }

                                            if (servers.isNotEmpty()) {
                                                Surface(
                                                    modifier = Modifier
                                                        .clickable {
                                                            showServerPicker = true
                                                            overlayInteractionTick++
                                                        }
                                                        .testTag("player_fullscreen_servers_button"),
                                                    shape = CircleShape,
                                                    color = DeepVioletContainer.copy(alpha = 0.92f),
                                                    border = BorderStroke(1.dp, ElectricViolet)
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Dns,
                                                            contentDescription = "Servidores",
                                                            tint = SoftLavender,
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                        Spacer(modifier = Modifier.width(5.dp))
                                                        Text(
                                                            text = "Servidores",
                                                            style = MaterialTheme.typography.labelMedium,
                                                            color = Color.White
                                                        )
                                                    }
                                                }
                                            }

                                            if (data.nextEpisode != null) {
                                                Surface(
                                                    modifier = Modifier
                                                        .clickable {
                                                            showFullscreenOverlay = false
                                                            onNavigateEpisode(data.nextEpisode)
                                                        }
                                                        .testTag("player_fullscreen_next_button"),
                                                    shape = CircleShape,
                                                    color = ElectricViolet.copy(alpha = 0.94f)
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Text(
                                                            text = "Sig.",
                                                            style = MaterialTheme.typography.labelMedium,
                                                            color = Color.White
                                                        )
                                                        Spacer(modifier = Modifier.width(2.dp))
                                                        Icon(
                                                            imageVector = Icons.Rounded.SkipNext,
                                                            contentDescription = "Siguiente capítulo",
                                                            tint = Color.White,
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                    }
                                                }
                                            }

                                            Surface(
                                                modifier = Modifier.size(34.dp),
                                                shape = CircleShape,
                                                color = ObsidianBlack.copy(alpha = 0.76f),
                                                border = BorderStroke(1.dp, PlumBorder.copy(alpha = 0.65f))
                                            ) {
                                                IconButton(
                                                    onClick = {
                                                        overlayInteractionTick++
                                                        hasWebError = false
                                                        reloadNonce++
                                                    },
                                                    modifier = Modifier.testTag("player_fullscreen_reload_button")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Refresh,
                                                        contentDescription = "Recargar servidor",
                                                        tint = Color.White,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            }

                                            Surface(
                                                modifier = Modifier.size(34.dp),
                                                shape = CircleShape,
                                                color = ObsidianBlack.copy(alpha = 0.76f),
                                                border = BorderStroke(1.dp, PlumBorder.copy(alpha = 0.65f))
                                            ) {
                                                IconButton(
                                                    onClick = { showFullscreenOverlay = false },
                                                    modifier = Modifier.testTag("player_hide_controls_button")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.VisibilityOff,
                                                        contentDescription = "Ocultar controles",
                                                        tint = Color.White,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            }

                                            if (isFullscreen) {
                                                Surface(
                                                    modifier = Modifier.size(34.dp),
                                                    shape = CircleShape,
                                                    color = ObsidianBlack.copy(alpha = 0.76f),
                                                    border = BorderStroke(1.dp, PlumBorder.copy(alpha = 0.65f))
                                                ) {
                                                    IconButton(
                                                        onClick = {
                                                            if (customFullscreenView != null) {
                                                                runCatching { customFullscreenCallback?.onCustomViewHidden() }
                                                                customFullscreenCallback = null
                                                                customFullscreenView = null
                                                            }
                                                            isFullscreen = false
                                                            showFullscreenOverlay = false
                                                        },
                                                        modifier = Modifier.testTag("player_fullscreen_button")
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.FullscreenExit,
                                                            contentDescription = "Salir de pantalla completa",
                                                            tint = Color.White,
                                                            modifier = Modifier.size(17.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (!isHorizontalLayout && effectivePlaybackState is UiState.Success) {
                val data = effectivePlaybackState.data
                val servers = data.servers
                val activeServer = servers.getOrNull(selectedServerIdx)
                val spanishMissingFallback = preferredAudio == "lat" &&
                    servers.isNotEmpty() &&
                    servers.none { it.isSpanish }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp)
                ) {
                    // Sleek non-duplicated actions (server embeds already provide play/pause/seek)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = {
                                runVideoJs("video.currentTime = Math.min((video.duration || 99999), video.currentTime + 85);")
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = DeepVioletContainer,
                                contentColor = SoftLavender
                            ),
                            border = BorderStroke(1.dp, ElectricViolet.copy(alpha = 0.7f)),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("player_skip_intro_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FastForward,
                                contentDescription = "Omitir intro",
                                tint = NeonVioletGlow,
                                modifier = Modifier.size(19.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Omitir intro (+85s)",
                                style = MaterialTheme.typography.labelLarge
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                hasWebError = false
                                reloadNonce++
                            },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, PlumBorder),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = PlumSurface,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("player_reload_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Recargar servidor",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Recargar")
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Prev / Next Episode Navigation Buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedButton(
                            onClick = { data.prevEpisode?.let(onNavigateEpisode) },
                            enabled = data.prevEpisode != null,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(
                                1.dp,
                                if (data.prevEpisode != null) PlumBorder else PlumBorder.copy(alpha = 0.35f)
                            ),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = PlumSurface,
                                contentColor = Color.White,
                                disabledContentColor = TextSecondary.copy(alpha = 0.45f)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("player_prev_episode_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SkipPrevious,
                                contentDescription = "Capítulo anterior",
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Cap. Anterior",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Button(
                            onClick = { data.nextEpisode?.let(onNavigateEpisode) },
                            enabled = data.nextEpisode != null,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ElectricViolet,
                                contentColor = Color.White,
                                disabledContainerColor = PlumSurface,
                                disabledContentColor = TextSecondary.copy(alpha = 0.45f)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("player_next_episode_button")
                        ) {
                            Text(
                                text = "Siguiente Cap.",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Rounded.SkipNext,
                                contentDescription = "Siguiente capítulo",
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Dedicated Single "Servidores" Button (opens modal picker)
                    if (servers.isNotEmpty()) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showServerPicker = true }
                                .testTag("player_servers_button"),
                            shape = RoundedCornerShape(16.dp),
                            color = PlumSurface,
                            border = BorderStroke(1.dp, ElectricViolet.copy(alpha = 0.65f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    modifier = Modifier.size(40.dp),
                                    shape = RoundedCornerShape(12.dp),
                                    color = DeepVioletContainer
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.Dns,
                                            contentDescription = "Servidores",
                                            tint = NeonVioletGlow,
                                            modifier = Modifier.size(21.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Servidores (${servers.size})",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = Color.White
                                    )
                                    if (activeServer != null) {
                                        val serverSubtitle = if (spanishMissingFallback) {
                                            "${activeServer.serverName} • ${activeServer.languageLabel} (sin Latino en este cap.)"
                                        } else {
                                            "${activeServer.serverName} • ${activeServer.languageLabel}"
                                        }
                                        Text(
                                            text = serverSubtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = SoftLavender,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Text(
                                    text = "Cambiar",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = NeonVioletGlow
                                )
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = NeonVioletGlow
                                )
                            }
                        }
                    }

                    // Quick Season Episodes Switcher
                    if (data.siblingEpisodes.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(20.dp))
                        Text(
                            text = "Capítulos disponibles (${data.siblingEpisodes.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(end = 8.dp)
                        ) {
                            items(data.siblingEpisodes, key = { it.slug }) { ep ->
                                val isCurrent = ep.slug == episodeSlug
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isCurrent) ElectricViolet else PlumSurface,
                                    border = BorderStroke(
                                        1.dp,
                                        if (isCurrent) NeonVioletGlow else PlumBorder
                                    ),
                                    modifier = Modifier
                                        .clickable(enabled = !isCurrent) {
                                            onNavigateEpisode(ep)
                                        }
                                        .testTag("player_ep_chip_${ep.slug}")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = "${ep.seasonNumber}x${ep.episodeNumber}",
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = if (isCurrent) Color.White else SoftLavender
                                        )
                                        Text(
                                            text = if (isCurrent) "Viendo" else "Cap. ${ep.episodeNumber}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isCurrent) Color.White.copy(alpha = 0.9f) else TextSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }

                }
            }
        }

        // In-player Server Picker Modal (works smoothly in both horizontal and vertical)
        val successData = currentEpisodeData
        if (showServerPicker && successData != null) {
            val servers = successData.servers
            val indexedServers = remember(servers) { servers.mapIndexed { idx, srv -> idx to srv } }
            val spanishServers = remember(indexedServers) { indexedServers.filter { it.second.isSpanish } }
            val originalServers = remember(indexedServers) { indexedServers.filter { !it.second.isSpanish } }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(ObsidianBlack.copy(alpha = 0.80f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { showServerPicker = false }
                    .padding(18.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 500.dp)
                        .heightIn(max = 430.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { /* consume click inside card */ }
                        .testTag("player_servers_modal"),
                    shape = RoundedCornerShape(20.dp),
                    color = PlumSurface,
                    border = BorderStroke(1.dp, ElectricViolet)
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.Hd,
                                    contentDescription = null,
                                    tint = NeonVioletGlow
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Elegir servidor",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = Color.White
                                )
                            }
                            IconButton(
                                onClick = { showServerPicker = false },
                                modifier = Modifier.testTag("player_servers_close_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Cerrar servidores",
                                    tint = TextSecondary
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            ServerModalSection(
                                title = "Español (Latino / Castellano)",
                                emptyText = "No hay audio en español para este capítulo.",
                                items = spanishServers,
                                selectedServerIdx = selectedServerIdx,
                                tagPrefix = "server_es",
                                onSelect = { idx ->
                                    manualServerOverride = idx
                                    hasWebError = false
                                    reloadNonce++
                                    showServerPicker = false
                                }
                            )

                            ServerModalSection(
                                title = "Idioma Original (Sub Español)",
                                emptyText = "No hay servidores en idioma original para este capítulo.",
                                items = originalServers,
                                selectedServerIdx = selectedServerIdx,
                                tagPrefix = "server_orig",
                                onSelect = { idx ->
                                    manualServerOverride = idx
                                    hasWebError = false
                                    reloadNonce++
                                    showServerPicker = false
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ServerModalSection(
    title: String,
    emptyText: String,
    items: List<Pair<Int, VideoServer>>,
    selectedServerIdx: Int,
    tagPrefix: String,
    onSelect: (Int) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(bottom = 8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Translate,
                contentDescription = null,
                tint = SoftLavender,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "$title (${items.size})",
                style = MaterialTheme.typography.labelLarge,
                color = SoftLavender
            )
        }
        if (items.isEmpty()) {
            Text(
                text = emptyText,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary.copy(alpha = 0.7f),
                modifier = Modifier.padding(vertical = 2.dp)
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items.forEachIndexed { pos, (globalIdx, srv) ->
                    val selected = globalIdx == selectedServerIdx
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(globalIdx) }
                            .testTag("${tagPrefix}_$pos"),
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) DeepVioletContainer else ObsidianBlack,
                        border = BorderStroke(
                            1.dp,
                            if (selected) ElectricViolet else PlumBorder
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = srv.serverName,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = Color.White
                                )
                                Text(
                                    text = srv.languageLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (selected) SoftLavender else TextSecondary
                                )
                            }
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = "Servidor seleccionado",
                                    tint = NeonVioletGlow,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun AdFreeWebPlayerBox(
    episodeSlug: String,
    server: VideoServer,
    reloadNonce: Int,
    isLifecycleActive: Boolean,
    onProgressChanged: (Int) -> Unit,
    onLoadError: () -> Unit,
    onWebViewReady: (WebView?) -> Unit,
    onCustomViewChanged: (View?, WebChromeClient.CustomViewCallback?) -> Unit
) {
    val loadKey = "${episodeSlug}_${server.serverId}_${server.directPlayerUrl}_$reloadNonce"
    val serverHost = remember(server.directPlayerUrl) {
        runCatching { Uri.parse(server.directPlayerUrl).host }.getOrNull()
    }
    var webViewGeneration by remember(loadKey) { mutableIntStateOf(0) }
    var autoRecoverAttempts by remember(loadKey) { mutableIntStateOf(0) }
    var pendingRenderRecovery by remember(loadKey) { mutableStateOf(false) }

    LaunchedEffect(isLifecycleActive, pendingRenderRecovery) {
        if (isLifecycleActive && pendingRenderRecovery) {
            pendingRenderRecovery = false
            webViewGeneration++
        }
    }

    fun safeDestroyWebView(wv: WebView?, rendererAlreadyGone: Boolean = false) {
        if (wv == null || wv.tag == "DESTROYED_WEBVIEW") return
        wv.tag = "DESTROYED_WEBVIEW"
        onWebViewReady(null)
        runCatching {
            wv.webChromeClient = null
            if (!rendererAlreadyGone) {
                wv.stopLoading()
                wv.loadUrl("about:blank")
                wv.clearHistory()
                wv.onPause()
            }
            (wv.parent as? ViewGroup)?.removeView(wv)
            wv.removeAllViews()
            wv.destroy()
        }
    }

    key(webViewGeneration) {
        var webViewRef by remember { mutableStateOf<WebView?>(null) }

        AndroidView(
            factory = { ctx ->
                WebView(ctx).apply {
                    val currentWebView = this
                    webViewRef = currentWebView
                    setBackgroundColor(AndroidColor.BLACK)
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        runCatching {
                            setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_BOUND, true)
                        }
                    }

                    runCatching {
                        CookieManager.getInstance().apply {
                            setAcceptCookie(true)
                            setAcceptThirdPartyCookies(currentWebView, true)
                        }
                    }

                    isHorizontalScrollBarEnabled = false
                    isVerticalScrollBarEnabled = false
                    overScrollMode = View.OVER_SCROLL_NEVER

                    settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        cacheMode = WebSettings.LOAD_DEFAULT
                        mediaPlaybackRequiresUserGesture = false
                        setSupportMultipleWindows(true)
                        javaScriptCanOpenWindowsAutomatically = false
                        allowContentAccess = true
                        loadWithOverviewMode = true
                        useWideViewPort = true
                        setSupportZoom(false)
                        builtInZoomControls = false
                        displayZoomControls = false
                        setNeedInitialFocus(false)
                        mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                        userAgentString =
                            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
                    }

                    // Inject popup/ad-overlay shield at document start in main frame AND all sub-iframes
                    runCatching {
                        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                            WebViewCompat.addDocumentStartJavaScript(
                                currentWebView,
                                AD_SHIELD_JS,
                                setOf("*")
                            )
                        }
                    }

                    runCatching {
                        if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_VIEW_RENDERER_CLIENT_BASIC_USAGE)) {
                            WebViewCompat.setWebViewRenderProcessClient(
                                currentWebView,
                                object : WebViewRenderProcessClient() {
                                    override fun onRenderProcessUnresponsive(
                                        view: WebView,
                                        renderer: WebViewRenderProcess?
                                    ) {
                                        // Do not force-terminate the renderer on transient video/JS stalls,
                                        // as terminate() triggers Chromium renderer crash logs (code -1).
                                    }

                                    override fun onRenderProcessResponsive(
                                        view: WebView,
                                        renderer: WebViewRenderProcess?
                                    ) = Unit
                                }
                            )
                        }
                    }

                    webChromeClient = object : WebChromeClient() {
                        override fun onProgressChanged(view: WebView?, newProgress: Int) {
                            onProgressChanged(newProgress)
                        }

                        override fun onCreateWindow(
                            view: WebView?,
                            isDialog: Boolean,
                            isUserGesture: Boolean,
                            resultMsg: Message?
                        ): Boolean {
                            return false
                        }

                        override fun onJsAlert(
                            view: WebView?,
                            url: String?,
                            message: String?,
                            result: JsResult?
                        ): Boolean {
                            result?.cancel()
                            return true
                        }

                        override fun onJsConfirm(
                            view: WebView?,
                            url: String?,
                            message: String?,
                            result: JsResult?
                        ): Boolean {
                            result?.cancel()
                            return true
                        }

                        override fun onJsPrompt(
                            view: WebView?,
                            url: String?,
                            message: String?,
                            defaultValue: String?,
                            result: JsPromptResult?
                        ): Boolean {
                            result?.cancel()
                            return true
                        }

                        override fun onJsBeforeUnload(
                            view: WebView?,
                            url: String?,
                            message: String?,
                            result: JsResult?
                        ): Boolean {
                            result?.confirm()
                            return true
                        }

                        override fun onPermissionRequest(request: PermissionRequest?) {
                            runCatching { request?.deny() }
                        }

                        override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                            onCustomViewChanged(view, callback)
                        }

                        override fun onHideCustomView() {
                            onCustomViewChanged(null, null)
                        }
                    }

                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            request: WebResourceRequest?
                        ): Boolean {
                            val uri = request?.url ?: return true
                            val scheme = uri.scheme?.lowercase(Locale.US).orEmpty()
                            if (scheme != "http" && scheme != "https") {
                                return true
                            }
                            val verdict = classifyHost(uri.host)
                            if (verdict == VERDICT_BLOCK_AD) {
                                return true
                            }
                            if (request.isForMainFrame && request.hasGesture() &&
                                verdict != VERDICT_ALLOW_PLAYER &&
                                !isSameBaseDomain(uri.host, serverHost)
                            ) {
                                return true
                            }
                            return false
                        }

                        override fun shouldInterceptRequest(
                            view: WebView?,
                            request: WebResourceRequest?
                        ): WebResourceResponse? {
                            val uri = request?.url ?: return super.shouldInterceptRequest(view, request)
                            val acceptHeader = request.requestHeaders?.get("Accept")
                                ?: request.requestHeaders?.get("accept")
                            if (shouldBlockAdRequest(
                                    urlString = uri.toString(),
                                    host = uri.host,
                                    encodedPath = uri.encodedPath,
                                    isForMainFrame = request.isForMainFrame,
                                    acceptHeader = acceptHeader,
                                    serverHost = serverHost
                                )
                            ) {
                                val pathLower = uri.encodedPath?.lowercase(Locale.US).orEmpty()
                                val mime = when {
                                    pathLower.endsWith(".js") -> "application/javascript"
                                    pathLower.endsWith(".css") -> "text/css"
                                    acceptHeader?.contains("text/html", ignoreCase = true) == true -> "text/html"
                                    else -> "text/plain"
                                }
                                return WebResourceResponse(
                                    mime,
                                    "utf-8",
                                    ByteArrayInputStream(ByteArray(0))
                                )
                            }
                            return super.shouldInterceptRequest(view, request)
                        }

                        override fun onReceivedError(
                            view: WebView?,
                            request: WebResourceRequest?,
                            error: WebResourceError?
                        ) {
                            super.onReceivedError(view, request, error)
                            if (request?.isForMainFrame == true) {
                                onLoadError()
                            }
                        }

                        override fun onReceivedHttpError(
                            view: WebView?,
                            request: WebResourceRequest?,
                            errorResponse: WebResourceResponse?
                        ) {
                            super.onReceivedHttpError(view, request, errorResponse)
                            if (request?.isForMainFrame == true && (errorResponse?.statusCode ?: 0) >= 400) {
                                onLoadError()
                            }
                        }

                        override fun onRenderProcessGone(
                            view: WebView?,
                            detail: RenderProcessGoneDetail?
                        ): Boolean {
                            if (view == webViewRef) {
                                webViewRef = null
                            }
                            safeDestroyWebView(view, rendererAlreadyGone = true)
                            val didCrash = detail?.didCrash() == true
                            if (!didCrash && autoRecoverAttempts < 1) {
                                autoRecoverAttempts++
                                if (isLifecycleActive) {
                                    webViewGeneration++
                                } else {
                                    pendingRenderRecovery = true
                                }
                            } else {
                                onLoadError()
                            }
                            return true
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            super.onPageFinished(view, url)
                            runCatching {
                                view?.takeIf { it.tag != "DESTROYED_WEBVIEW" }
                                    ?.evaluateJavascript(AD_SHIELD_JS, null)
                            }
                        }
                    }

                    onWebViewReady(this)
                    loadServerIntoWebView(this, server)
                    tag = loadKey
                }
            },
            update = { view ->
                if (view.tag != "DESTROYED_WEBVIEW") {
                    onWebViewReady(view)
                    if (view.tag != loadKey) {
                        loadServerIntoWebView(view, server)
                        view.tag = loadKey
                    }
                }
            },
            onRelease = { released ->
                if (released == webViewRef) {
                    webViewRef = null
                }
                safeDestroyWebView(released, rendererAlreadyGone = false)
            },
            modifier = Modifier.fillMaxSize()
        )
    }
}

private fun loadServerIntoWebView(webView: WebView, server: VideoServer) {
    if (server.isPrimeload) {
        val cleanIframeHtml = """
            <!DOCTYPE html>
            <html>
            <head>
              <meta name="viewport" content="width=device-width,initial-scale=1.0,maximum-scale=1.0,user-scalable=no">
              <style>
                html, body { margin:0; padding:0; width:100%; height:100%; background:#000; overflow:hidden; }
                iframe { border:none; width:100%; height:100%; display:block; }
              </style>
            </head>
            <body>
              <iframe id="lix-frame"
                src="${server.directPlayerUrl}"
                allowfullscreen="true"
                webkitallowfullscreen="true"
                mozallowfullscreen="true"
                allow="autoplay; fullscreen; encrypted-media; picture-in-picture">
              </iframe>
            </body>
            </html>
        """.trimIndent()
        webView.loadDataWithBaseURL(
            "https://primeload.co/",
            cleanIframeHtml,
            "text/html",
            "UTF-8",
            null
        )
    } else {
        webView.loadUrl(
            server.directPlayerUrl,
            mapOf("Referer" to "https://doramasflix.io/")
        )
    }
}
