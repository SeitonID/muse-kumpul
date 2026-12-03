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
        })();
    """.trimIndent()
}
