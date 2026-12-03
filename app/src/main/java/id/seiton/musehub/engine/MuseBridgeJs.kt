package id.seiton.musehub.engine

/**
 * Scoped DOM + React-safe prompt/reply bridge injected into the single embedded Muse WebView.
 *
 * Fixes both root causes found in muse-desktop/src/injected/discussion-agent.js:
 * 1) Never slices `document.body.innerText` (which leaked sidebar history like "Review DealCheck...").
 *    Instead, snapshots existing message bubble nodes inside the main chat container BEFORE sending
 *    and reads ONLY the newly appended assistant message bubble.
 * 2) Never requires `nowLen > beforeLen + prompt.length + 15` (which caused timeouts on short replies).
 *    Instead, waits for a new non-user message node to appear and stabilize across 2 polls.
 */
object MuseBridgeJs {
    val SCRIPT: String = """
        (function () {
          if (window.__museAndroidBridgeReady) return;
          window.__museAndroidBridgeReady = true;

          function findComposer() {
            var selectors = [
              'textarea[placeholder]',
              'textarea',
              '[contenteditable="true"][role="textbox"]',
              '[contenteditable="true"]'
            ];
            for (var i = 0; i < selectors.length; i++) {
              var els = Array.prototype.slice.call(document.querySelectorAll(selectors[i]));
              for (var j = 0; j < els.length; j++) {
                var el = els[j];
                var r = el.getBoundingClientRect();
                if (r.width > 80 && r.height > 16 && !el.disabled) {
                  return el;
                }
              }
            }
            return null;
          }

          function findSendButton() {
            var btns = Array.prototype.slice.call(document.querySelectorAll('button, [role="button"]'));
            for (var i = 0; i < btns.length; i++) {
              var b = btns[i];
              if (b.disabled) continue;
              var label = ((b.getAttribute('aria-label') || '') + ' ' + (b.innerText || '')).toLowerCase();
              if (/\b(send|kirim|submit)\b/.test(label)) {
                return b;
              }
            }
            return null;
          }

          function setComposerValue(el, text) {
            el.focus();
            if (el.tagName === 'TEXTAREA' || el.tagName === 'INPUT') {
              var desc = Object.getOwnPropertyDescriptor(window.HTMLTextAreaElement.prototype, 'value');
              if (desc && desc.set) desc.set.call(el, text);
              else el.value = text;
              el.dispatchEvent(new Event('input', { bubbles: true }));
              el.dispatchEvent(new Event('change', { bubbles: true }));
            } else {
              document.execCommand('selectAll', false, null);
              document.execCommand('insertText', false, text);
              el.dispatchEvent(new Event('input', { bubbles: true }));
            }
          }

          function collectMessageTexts() {
            var mainRoot = document.querySelector('main') || document.body;
            if (!mainRoot) return [];
            var selectors = [
              '[data-message-id]',
              '[data-testid*="message"]',
              'article',
              '[role="article"]',
              '[role="listitem"]'
            ];
            var nodes = [];
            for (var i = 0; i < selectors.length; i++) {
              var found = Array.prototype.slice.call(mainRoot.querySelectorAll(selectors[i]));
              var visible = found.filter(function (n) {
                if (n.closest('nav, aside, [role="navigation"]')) return false;
                var txt = (n.innerText || '').trim();
                return txt.length > 0;
              });
              if (visible.length > 0) {
                nodes = visible;
                break;
              }
            }
            return nodes.map(function (n) { return (n.innerText || '').trim(); });
          }

          function normalizePromptKey(s) {
            return String(s || '').replace(/\s+/g, ' ').trim().slice(0, 80).toLowerCase();
          }

          window.__museSendPrompt = async function (requestId, prompt, timeoutMs) {
            var composer = findComposer();
            if (!composer) {
              if (window.MuseAndroidBridge) {
                window.MuseAndroidBridge.onDiscussionReply(
                  requestId,
                  false,
                  '',
                  'Input chat Muse tidak ditemukan (pastikan akun sudah login di tab Muse).'
                );
              }
              return;
            }

            var beforeMsgs = collectMessageTexts();
            var beforeCount = beforeMsgs.length;
            var promptHead = normalizePromptKey(prompt);

            setComposerValue(composer, prompt);
            await new Promise(function (r) { setTimeout(r, 300); });

            var sendBtn = findSendButton();
            if (sendBtn) {
              sendBtn.click();
            } else {
              composer.dispatchEvent(new KeyboardEvent('keydown', { key: 'Enter', code: 'Enter', bubbles: true }));
            }

            var deadline = Date.now() + (timeoutMs || 75000);
            var lastCandidate = '';
            var stableTicks = 0;

            while (Date.now() < deadline) {
              await new Promise(function (r) { setTimeout(r, 1200); });
              var nowMsgs = collectMessageTexts();
              if (nowMsgs.length > beforeCount) {
                var added = nowMsgs.slice(beforeCount);
                // Filter out the user's own echoed prompt bubble
                var assistantBubbles = added.filter(function (t) {
                  var norm = normalizePromptKey(t);
                  if (!norm) return false;
                  if (promptHead && norm.indexOf(promptHead) === 0 && norm.length <= promptHead.length + 40) return false;
                  return true;
                });
                if (assistantBubbles.length > 0) {
                  var candidate = assistantBubbles[assistantBubbles.length - 1].trim();
                  if (candidate.length >= 2) {
                    if (candidate === lastCandidate) {
                      stableTicks += 1;
                      if (stableTicks >= 2) {
                        if (window.MuseAndroidBridge) {
                          window.MuseAndroidBridge.onDiscussionReply(requestId, true, candidate, '');
                        }
                        return;
                      }
                    } else {
                      lastCandidate = candidate;
                      stableTicks = 0;
                    }
                  }
                }
              }
            }

            if (lastCandidate.length >= 2 && window.MuseAndroidBridge) {
              window.MuseAndroidBridge.onDiscussionReply(requestId, true, lastCandidate, '');
              return;
            }
            if (window.MuseAndroidBridge) {
              window.MuseAndroidBridge.onDiscussionReply(
                requestId,
                false,
                '',
                'Timeout menunggu balasan baru dari akun Muse.'
              );
            }
          };

          // --- Best-effort Token Quota Reader (Settings -> General -> Usage) ---
          var lastTokenKey = '';
          var tokenCheckActive = false;
          var tokenStep = 0;
          var tokenTries = 0;

          function cleanTxt(s, max) {
            return String(s || '').replace(/\s+/g, ' ').trim().slice(0, max || 120);
          }

          function extractTokenQuota(text) {
            var t = String(text || '');
            if (!/usage|pemakaian/i.test(t) || !/token/i.test(t)) return null;
            var idx = t.search(/usage|pemakaian/i);
            var block = t.slice(idx, idx + 1600);
            var unlimited = /unlimited/i.test(block);
            var usedMatch = block.match(/(\d{1,3})\s*%\s*(used|terpakai|digunakan)/i);
            var remMatch = block.match(/(\d{1,3})\s*%\s*(sisa|remaining|tersisa|left|remains)/i);
            var usedPct = usedMatch ? parseInt(usedMatch[1], 10) : null;
            var remainingPct = remMatch ? parseInt(remMatch[1], 10) : null;
            if (usedPct !== null && (usedPct < 0 || usedPct > 100)) usedPct = null;
            if (remainingPct !== null && (remainingPct < 0 || remainingPct > 100)) remainingPct = null;
            if (remainingPct === null && usedPct !== null) remainingPct = 100 - usedPct;
            if (usedPct === null && remainingPct !== null) usedPct = 100 - remainingPct;
            if (!unlimited && remainingPct === null) return null;

            var resetText = '';
            var rm = block.match(/week(?:ly)?\s+limit\s+resets?\s*(?:on|in|at)?\s*([^\n]{1,60})/i) ||
                     block.match(/resets?\s*(?:on|in|at)?\s*([^\n]{1,60})/i);
            if (rm) {
              var r = cleanTxt(rm[1] || rm[0], 60).replace(/^(on|in|at)\s+/i, '').split(/\.|Additional|Upgrade/i)[0].trim();
              if (r) resetText = 'Reset ' + r;
            }
            var additionalText = '';
            var am = block.match(/additional\s+tokens?[\s\S]{0,140}/i);
            if (am) {
              additionalText = cleanTxt(am[0], 140).split(/Never expires|Upgrade|Language/i)[0].trim();
            }
            var plan = '';
            var pm = block.match(/(free|power|maximum)\s*plan/i);
            if (pm) plan = pm[1].charAt(0).toUpperCase() + pm[1].slice(1);
            return {
              remainingPct: remainingPct,
              usedPct: usedPct,
              plan: plan,
              resetText: resetText,
              additionalText: additionalText,
              unlimited: !!unlimited
            };
          }

          function scanTokenQuota() {
            try {
              if (!document.body) return false;
              if (!/usage|pemakaian/i.test(document.body.textContent || '')) return false;
              var data = extractTokenQuota(document.body.innerText || '');
              if (!data) return false;
              var key = JSON.stringify(data);
              if (key === lastTokenKey) return true;
              lastTokenKey = key;
              if (window.MuseAndroidBridge && window.MuseAndroidBridge.onTokenQuota) {
                window.MuseAndroidBridge.onTokenQuota(key);
              }
              return true;
            } catch (e) {
              return false;
            }
          }

          function findClickableLabel(re) {
            var els = document.querySelectorAll('button, [role="button"], a, [role="menuitem"]');
            for (var i = 0; i < els.length; i++) {
              var txt = (els[i].innerText || '').trim();
              if (txt.length > 0 && txt.length < 40 && re.test(txt)) return els[i];
            }
            return null;
          }

          function tokenTick() {
            if (scanTokenQuota()) {
              tokenCheckActive = false;
              return;
            }
            if (!tokenCheckActive) return;
            tokenTries += 1;
            if (tokenTries > 14) {
              tokenCheckActive = false;
              return;
            }
            if (tokenStep === 0) {
              var sbtn = findClickableLabel(/^(settings|pengaturan)$/i);
              if (sbtn) { sbtn.click(); tokenStep = 1; }
            } else if (tokenStep === 1) {
              var gtab = findClickableLabel(/^(general|umum)$/i);
              if (gtab) { gtab.click(); tokenStep = 2; }
            }
          }

          window.__museRequestTokenCheck = function () {
            tokenCheckActive = true;
            tokenStep = 0;
            tokenTries = 0;
            lastTokenKey = '';
            tokenTick();
          };

          setInterval(tokenTick, 4500);
        })();
    """.trimIndent()
}
