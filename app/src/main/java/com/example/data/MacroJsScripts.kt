package com.example.data

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

object MacroJsScripts {

    private val json = Json { encodeDefaults = true }

    fun buildInspectPageScript(
        targetUrlPattern: String,
        verifyKeywords: List<String>,
        skipKeywords: List<String>,
        actionKeywords: List<String>,
        openTaskKeywords: List<String> = listOf(
            "Commencer",
            "Ouvrir le lien",
            "Ouvrir la tâche",
            "Effectuer la tâche",
            "Accéder à la tâche",
            "Ouvrir",
            "Open link",
            "Start task"
        ),
        emptyStateMarkers: List<String> = emptyList(),
        filterLabel: String = "",
        accountFilter: String = ""
    ): String {
        val patternJson = json.encodeToString(targetUrlPattern)
        val verifyJson = json.encodeToString(verifyKeywords)
        val skipJson = json.encodeToString(skipKeywords)
        val actionJson = json.encodeToString(actionKeywords)
        val openTaskJson = json.encodeToString(openTaskKeywords)
        val extraEmptyJson = json.encodeToString(emptyStateMarkers)
        val filterLabelJson = json.encodeToString(filterLabel)
        val accountFilterJson = json.encodeToString(accountFilter)

        return """
        (function() {
            try {
                var bodyText = (document.body && document.body.innerText) ? document.body.innerText : '';
                var norm = function(s) {
                    return (s || '').toString().trim().toLowerCase()
                        .normalize('NFD').replace(/[\u0300-\u036f]/g, '');
                };
                var bodyNorm = norm(bodyText);
                var pattern = norm($patternJson);
                var verifyKeys = $verifyJson.map(norm);
                var skipKeys = $skipJson.map(norm);
                var actionKeys = $actionJson.map(norm);
                var openTaskKeys = $openTaskJson.map(norm);
                var extraEmptyKeys = $extraEmptyJson.map(norm);
                var filterLabel = norm($filterLabelJson);
                var accountFilter = norm($accountFilterJson);
                var currentHost = norm(location.hostname);

                var isVisible = function(el) {
                    if (!el) return false;
                    var style = window.getComputedStyle(el);
                    if (style.display === 'none' || style.visibility === 'hidden' || parseFloat(style.opacity) === 0) return false;
                    var rect = el.getBoundingClientRect();
                    return rect.width > 4 && rect.height > 4;
                };

                // 1. Parse today's balance
                var balanceUsd = null;
                var balMatch = bodyText.match(/(?:aujourd'hui|today|solde|balance|gagn[ée]|earned)[^\d\$\n]{0,24}\$\s*([0-9]+(?:\.[0-9]+)?)/i);
                if (balMatch && balMatch[1]) {
                    balanceUsd = parseFloat(balMatch[1]);
                }

                // 2. Parse task reward
                var rewardUsd = null;
                var rewMatch = bodyText.match(/(?:récompense|recompense|reward|gain)[^\d\$\n]{0,20}\$\s*([0-9]+(?:\.[0-9]+)?)/i);
                if (rewMatch && rewMatch[1]) {
                    rewardUsd = parseFloat(rewMatch[1]);
                }

                // 3. Parse @handle
                var accountHandle = null;
                var handleMatch = bodyText.match(/@([a-zA-Z0-9._]{2,35})/);
                if (handleMatch && handleMatch[0]) {
                    accountHandle = handleMatch[0];
                }

                // 4. Locate filter bar anchor ("Meilleure récompense" / "Tous les types" / "Tous les réseaux") and green check (✓)
                var filterBarBottomY = -1;
                var preferredAnchorBottomY = -1;
                var filterAnchors = ['meilleure recompense', 'tous les types', 'tous les reseaux'];
                var allHeaderCandidates = document.querySelectorAll('select, button, a, span, label, p, h2, h3, h4, div');
                for (var fh = 0; fh < allHeaderCandidates.length && fh < 450; fh++) {
                    var fel = allHeaderCandidates[fh];
                    if (!isVisible(fel)) continue;
                    var frect = fel.getBoundingClientRect();
                    if (frect.height > 92 || frect.bottom <= 10 || frect.bottom >= window.innerHeight * 0.78) continue;
                    var rawF = fel.tagName === 'SELECT' && fel.options && fel.selectedIndex >= 0
                        ? (fel.options[fel.selectedIndex].text || '')
                        : (fel.innerText || '');
                    var ftxt = norm(rawF);
                    if (!ftxt || ftxt.length > 75) continue;
                    if (ftxt.indexOf('meilleure recompense') !== -1) {
                        if (preferredAnchorBottomY < 0 || frect.bottom < preferredAnchorBottomY) {
                            preferredAnchorBottomY = frect.bottom;
                        }
                    } else {
                        for (var fa = 0; fa < filterAnchors.length; fa++) {
                            if (ftxt.indexOf(filterAnchors[fa]) !== -1) {
                                if (filterBarBottomY < 0 || frect.bottom < filterBarBottomY) {
                                    filterBarBottomY = frect.bottom;
                                }
                                break;
                            }
                        }
                    }
                }
                if (preferredAnchorBottomY > 0) {
                    filterBarBottomY = preferredAnchorBottomY;
                }

                var isInsideChromeChrome = function(el) {
                    if (!el || !el.closest) return false;
                    return !!el.closest('header, nav, footer, .footer, .navbar, [role="navigation"]');
                };

                var isInsideModal = function(el) {
                    if (!el || !el.closest) return false;
                    return !!el.closest('[role="dialog"], .modal, [class*="modal"], [class*="dialog"], [class*="drawer"], [class*="popup"]');
                };

                var hasConfirmBox = bodyNorm.indexOf('confirmer ton abonnement') !== -1 ||
                    bodyNorm.indexOf('confirmer votre abonnement') !== -1 ||
                    bodyNorm.indexOf('annuler la tache') !== -1 ||
                    bodyNorm.indexOf('le lien ne marche pas') !== -1 ||
                    bodyNorm.indexOf('verifier mon abonnement') !== -1;

                var checkTopY = -1;
                var checkCandidates = document.querySelectorAll('svg, i, span, div');
                for (var cc = 0; cc < checkCandidates.length && cc < 280; cc++) {
                    var cel = checkCandidates[cc];
                    if (!isVisible(cel) || isInsideChromeChrome(cel)) continue;
                    if (!hasConfirmBox && !isInsideModal(cel)) continue;
                    var cls = norm(cel.className && cel.className.toString ? cel.className.toString() : '');
                    var dataIcon = norm(cel.getAttribute('data-icon') || cel.getAttribute('aria-label') || '');
                    var txtC = (cel.innerText || '').trim();
                    var isCheckBadge = txtC === '✓' || txtC === '✔' || txtC === '✅' ||
                        cls.indexOf('check') !== -1 || dataIcon.indexOf('check') !== -1;
                    if (isCheckBadge && cls.indexOf('btn-') === -1 && cel.tagName !== 'BUTTON') {
                        var crect = cel.getBoundingClientRect();
                        if (crect.top > 40) {
                            checkTopY = crect.bottom;
                            break;
                        }
                    }
                }

                // 5. Find target link across anchors, data-* attributes, onclick, and modal/task text (never navbar/footer!)
                var socialDomains = ['instagram.com', 'tiktok.com', 'facebook.com', 'fb.com', 'youtube.com', 'youtu.be', 'x.com', 'twitter.com', 't.me', 'threads.net', 'vk.com'];
                var matchesAllowedDomain = function(urlStr) {
                    var u = norm(urlStr);
                    if (!u || u.indexOf('javascript:') === 0 || u.indexOf('mailto:') === 0) return false;
                    if (currentHost && u.indexOf(currentHost) !== -1) {
                        if (u.indexOf('/go') === -1 && u.indexOf('/redirect') === -1 && u.indexOf('url=') === -1) {
                            return false;
                        }
                    }
                    if (pattern && u.indexOf(pattern) !== -1) return true;
                    for (var d = 0; d < socialDomains.length; d++) {
                        if (u.indexOf(socialDomains[d]) !== -1) return true;
                    }
                    return false;
                };

                var minTaskTopY = filterBarBottomY > 0 ? Math.max(40, filterBarBottomY - 8) : 60;
                var targetUrl = null;
                var fallbackUrl = null;
                var anchors = document.querySelectorAll('a[href]');
                for (var i = 0; i < anchors.length; i++) {
                    var aEl = anchors[i];
                    if (!isVisible(aEl) || isInsideChromeChrome(aEl)) continue;
                    var href = aEl.href || '';
                    if (matchesAllowedDomain(href)) {
                        var arect = aEl.getBoundingClientRect();
                        if (pattern && norm(href).indexOf(pattern) !== -1 && (isInsideModal(aEl) || arect.top >= minTaskTopY)) {
                            if (checkTopY > 0 && arect.top >= checkTopY - 14 && arect.top <= checkTopY + 260) {
                                targetUrl = href;
                                break;
                            }
                            if (!fallbackUrl) fallbackUrl = href;
                        }
                        if (checkTopY > 0 && arect.top >= checkTopY - 14 && arect.top <= checkTopY + 260) {
                            targetUrl = href;
                            break;
                        }
                        if (isInsideModal(aEl) || arect.top >= minTaskTopY) {
                            if (!fallbackUrl) fallbackUrl = href;
                        }
                    }
                }
                if (!targetUrl) targetUrl = fallbackUrl;

                if (!targetUrl) {
                    var dataEls = document.querySelectorAll('[data-url],[data-href],[data-link],[onclick]');
                    for (var k = 0; k < dataEls.length; k++) {
                        var dEl = dataEls[k];
                        if (!isVisible(dEl) || isInsideChromeChrome(dEl)) continue;
                        var drect = dEl.getBoundingClientRect();
                        if (!isInsideModal(dEl) && drect.top < minTaskTopY) continue;
                        var candidateAttr = dEl.getAttribute('data-url') || dEl.getAttribute('data-href') || dEl.getAttribute('data-link') || '';
                        if (matchesAllowedDomain(candidateAttr)) {
                            targetUrl = candidateAttr;
                            break;
                        }
                        var onclickAttr = dEl.getAttribute('onclick') || '';
                        var ocMatch = onclickAttr.match(/https?:\/\/[^'"\s)]+/i);
                        if (ocMatch && ocMatch[0] && matchesAllowedDomain(ocMatch[0])) {
                            targetUrl = ocMatch[0];
                            break;
                        }
                    }
                }
                if (!targetUrl && (checkTopY > 0 || document.querySelector('[role="dialog"], .modal, [class*="modal"]'))) {
                    var modalContainer = document.querySelector('[role="dialog"], .modal, [class*="modal"]') || document.body;
                    var modalText = modalContainer ? (modalContainer.innerText || '') : bodyText;
                    var urlRegex = /(?:https?:\/\/)?(?:www\.)?(?:instagram\.com|tiktok\.com|facebook\.com|youtube\.com|youtu\.be|x\.com|twitter\.com|threads\.net|t\.me)\/[a-zA-Z0-9._\-/?=&%]+/gi;
                    var matches = modalText.match(urlRegex);
                    if (matches && matches.length > 0) {
                        for (var m = 0; m < matches.length; m++) {
                            var candidate = matches[m];
                            if (matchesAllowedDomain(candidate)) {
                                targetUrl = candidate.indexOf('http') === 0 ? candidate : ('https://' + candidate);
                                break;
                            }
                        }
                    }
                }

                var taskNetwork = null;
                if (targetUrl) {
                    var tuNorm = norm(targetUrl);
                    if (tuNorm.indexOf('instagram.com') !== -1) taskNetwork = 'IG';
                    else if (tuNorm.indexOf('tiktok.com') !== -1) taskNetwork = 'TikTok';
                    else if (tuNorm.indexOf('youtube.com') !== -1 || tuNorm.indexOf('youtu.be') !== -1) taskNetwork = 'YT';
                    else if (tuNorm.indexOf('facebook.com') !== -1 || tuNorm.indexOf('fb.com') !== -1) taskNetwork = 'FB';
                    else if (tuNorm.indexOf('x.com') !== -1 || tuNorm.indexOf('twitter.com') !== -1) taskNetwork = 'X';
                    else if (tuNorm.indexOf('t.me') !== -1) taskNetwork = 'TG';
                    else if (tuNorm.indexOf('threads.net') !== -1) taskNetwork = 'Threads';
                } else {
                    if (bodyNorm.indexOf("s'abonner sur tiktok") !== -1 || bodyNorm.indexOf('sur tiktok') !== -1) taskNetwork = 'TikTok';
                    else if (bodyNorm.indexOf("s'abonner sur instagram") !== -1 || bodyNorm.indexOf('sur instagram') !== -1) taskNetwork = 'IG';
                }

                // 6. Inspect visible buttons / interactive task items below filter bar
                var clickables = document.querySelectorAll('button, a, [role="button"], input[type="submit"], input[type="button"], [onclick]');
                var hasVerify = false;
                var hasSkip = false;
                var hasAction = false;
                var hasOpenTask = false;
                var hasLinkBelowCheck = false;
                var filterLabels = ['tous les reseaux', 'tous les types', 'meilleure recompense', 'plus recente'];

                for (var j = 0; j < clickables.length; j++) {
                    var el = clickables[j];
                    if (!isVisible(el) || isInsideChromeChrome(el)) continue;
                    if (el.disabled || el.getAttribute('aria-disabled') === 'true') continue;
                    var txt = norm(el.innerText || el.value || el.getAttribute('aria-label') || '');
                    if (!txt) continue;

                    var isFilterBtn = false;
                    for (var fl = 0; fl < filterLabels.length; fl++) {
                        if (txt === filterLabels[fl]) { isFilterBtn = true; break; }
                    }
                    if (isFilterBtn) continue;

                    var rectJ = el.getBoundingClientRect();

                    for (var v = 0; v < verifyKeys.length; v++) {
                        if (verifyKeys[v] && txt.indexOf(verifyKeys[v]) !== -1) { hasVerify = true; break; }
                    }
                    for (var s = 0; s < skipKeys.length; s++) {
                        if (skipKeys[s] && txt.indexOf(skipKeys[s]) !== -1) { hasSkip = true; break; }
                    }
                    for (var a = 0; a < actionKeys.length; a++) {
                        if (actionKeys[a] && (txt === actionKeys[a] || (actionKeys[a].length >= 4 && txt.indexOf(actionKeys[a]) !== -1 && txt.indexOf('abonnement') === -1 && txt.indexOf('following') === -1 && txt.indexOf('abonne') === -1))) {
                            hasAction = true;
                            break;
                        }
                    }
                    if ((checkTopY > 0 && rectJ.top >= checkTopY - 14 && rectJ.top <= checkTopY + 280) ||
                        (hasConfirmBox && (isInsideModal(el) || rectJ.top >= 70))) {
                        var hrefJ = norm(el.href || el.getAttribute('href') || '');
                        if (txt.indexOf('verifier') === -1 && txt.indexOf('annuler') === -1 && txt.indexOf('passer') === -1 && txt.indexOf('commencer') === -1 &&
                            (hrefJ.indexOf('http') !== -1 || hrefJ.indexOf('/go') !== -1 || hrefJ.indexOf('/redirect') !== -1 ||
                             txt.indexOf('http') !== -1 || txt.indexOf('ouvrir') !== -1 || txt.indexOf('lien') !== -1 ||
                             txt.indexOf('tiktok') !== -1 || txt.indexOf('instagram') !== -1 || txt.indexOf('@') === 0 || txt.indexOf('acceder') !== -1)) {
                            hasLinkBelowCheck = true;
                        }
                    }
                    if (!hasConfirmBox && (isInsideModal(el) || rectJ.top >= minTaskTopY)) {
                        for (var o = 0; o < openTaskKeys.length; o++) {
                            if (openTaskKeys[o] && txt.indexOf(openTaskKeys[o]) !== -1) {
                                hasOpenTask = true;
                                break;
                            }
                        }
                    }
                }

                // Also detect "Vérifier mon abonnement" styled as text/div/span inside "Confirmer ton abonnement"
                if (!hasVerify) {
                    var verifyEls = document.querySelectorAll('button, a, [role="button"], span, div, p, label');
                    for (var ve = 0; ve < verifyEls.length && ve < 400; ve++) {
                        var vel = verifyEls[ve];
                        if (!isVisible(vel) || isInsideChromeChrome(vel)) continue;
                        var vtxt = norm(vel.innerText || '');
                        if (!vtxt || vtxt.length > 65) continue;
                        if (vtxt.indexOf('verifier mon abonnement') !== -1 || vtxt === 'verifier la tache') {
                            hasVerify = true;
                            break;
                        }
                    }
                }

                // Fallback: clickable task card/row directly below "Tous les types - Meilleure récompense"
                if (!hasOpenTask && !hasConfirmBox && !hasLinkBelowCheck) {
                    var rewardRegex = /\x24\s*\d|\d+[.,]\d+\s*\x24|\d+\s*(?:pts|coins?|credits?)/i;
                    var taskWords = ["s'abonner", 'abonner', 'suivre', 'follow', 'commencer', 'effectuer', 'faire', 'demarrer', 'aimer', "j'aime", 'like', 'comment', 'voir', 'regarder', 'gagner', 'participer', 'tiktok', 'instagram', 'youtube', 'facebook', 'telegram', 'threads'];
                    var cards = document.querySelectorAll('div, li, article, section, tr, a, button');
                    for (var tc = 0; tc < cards.length && tc < 420; tc++) {
                        var card = cards[tc];
                        if (!isVisible(card) || isInsideChromeChrome(card)) continue;
                        var crectT = card.getBoundingClientRect();
                        if (crectT.top < minTaskTopY || crectT.height < 26 || crectT.height > 300 || crectT.width < 40) continue;
                        var ctxt = norm(card.innerText || card.getAttribute('aria-label') || '');
                        if (ctxt.length < 3 || ctxt.length > 360) continue;
                        if (filterLabels.indexOf(ctxt) !== -1) continue;
                        if (ctxt.length <= 80 && (ctxt.indexOf('meilleure recompense') !== -1 || ctxt.indexOf('tous les types') !== -1 || ctxt.indexOf('tous les reseaux') !== -1 || ctxt.indexOf('plus recente') !== -1)) continue;
                        var hasTaskCue = rewardRegex.test(ctxt);
                        if (!hasTaskCue) {
                            for (var tw = 0; tw < taskWords.length; tw++) {
                                if (ctxt.indexOf(taskWords[tw]) !== -1) { hasTaskCue = true; break; }
                            }
                        }
                        if (!hasTaskCue) {
                            var cardStyle = window.getComputedStyle(card);
                            if (cardStyle.cursor === 'pointer' && crectT.width >= 120 && ctxt.length >= 6) {
                                hasTaskCue = true;
                            }
                        }
                        if (hasTaskCue) {
                            hasOpenTask = true;
                            break;
                        }
                    }
                }

                // 7. Task title & Task type classification
                var taskTitle = null;
                var titleMatch = bodyText.match(/(S['’]abonner[^\n]{3,80}|Ouvrez[^\n]{4,80}|Suivez[^\n]{4,80}|Abonnez[^\n]{4,80}|Aimez[^\n]{4,80}|Follow[^\n]{4,80}|Like[^\n]{4,80}|Comment[^\n]{4,80}|Watch[^\n]{4,80})/i);
                if (titleMatch && titleMatch[1]) {
                    taskTitle = titleMatch[1].trim();
                }

                var contextForType = norm(taskTitle || bodyText.slice(0, 600));
                var taskType = 'FOLLOW';
                if (contextForType.indexOf('like') !== -1 || contextForType.indexOf('aimez') !== -1 || contextForType.indexOf("j'aime") !== -1 || contextForType.indexOf('aimer') !== -1) {
                    taskType = 'LIKE';
                } else if (contextForType.indexOf('comment') !== -1) {
                    taskType = 'COMMENT';
                } else if (contextForType.indexOf('regarder') !== -1 || contextForType.indexOf('watch') !== -1 || contextForType.indexOf('vue') !== -1 || contextForType.indexOf('visionn') !== -1) {
                    taskType = 'VIEW';
                } else if (contextForType.indexOf('suiv') !== -1 || contextForType.indexOf('follow') !== -1 || contextForType.indexOf('abonn') !== -1 || contextForType.indexOf('subscrib') !== -1) {
                    taskType = 'FOLLOW';
                }

                // 8. Microtask processing conditions
                var hasPasswordInput = !!document.querySelector('input[type="password"]');
                var isLoggedOut = (hasPasswordInput || ((bodyNorm.indexOf('se connecter') !== -1 || bodyNorm.indexOf('log in') !== -1 || bodyNorm.indexOf('connexion') !== -1) && filterBarBottomY < 0)) && !targetUrl && !hasVerify && !hasOpenTask;

                var captchaKeys = ['captcha', 'recaptcha', 'hcaptcha', 'cloudflare', 'verify you are human', 'prouvez que vous etes humain', 'trop de requetes', 'too many requests', 'rate limit', 'temporairement bloque'];
                var captchaOrLimit = false;
                for (var c = 0; c < captchaKeys.length; c++) {
                    if (bodyNorm.indexOf(captchaKeys[c]) !== -1) { captchaOrLimit = true; break; }
                }
                if (!captchaOrLimit && document.querySelector('iframe[src*="captcha"], iframe[src*="turnstile"]')) {
                    captchaOrLimit = true;
                }

                var emptyKeys = ['aucune tache', '0 tache', 'plus de taches', '0 disponibles', 'no tasks available', 'no more tasks', 'pas de taches', 'revenez plus tard', 'come back later', 'all tasks completed', 'aucune campagne'];
                for (var ee = 0; ee < extraEmptyKeys.length; ee++) {
                    if (extraEmptyKeys[ee] && emptyKeys.indexOf(extraEmptyKeys[ee]) === -1) {
                        emptyKeys.push(extraEmptyKeys[ee]);
                    }
                }
                var noTasks = false;
                for (var n = 0; n < emptyKeys.length; n++) {
                    if (emptyKeys[n] && bodyNorm.indexOf(emptyKeys[n]) !== -1) { noTasks = true; break; }
                }

                var successKeys = ['verification reussie', 'tache validee', 'abonnement confirme', 'credite', 'task completed', 'verified successfully', 'recompense ajoutee', 'bravo'];
                var verifySucceeded = false;
                for (var vs = 0; vs < successKeys.length; vs++) {
                    if (bodyNorm.indexOf(successKeys[vs]) !== -1) { verifySucceeded = true; break; }
                }

                var failKeys = ["vous n'etes pas abonne", 'pas abonne', 'not following', 'subscription not found', 'echec de verification', 'verification failed', 'action non detectee', 'veuillez suivre', 'please follow', 'please like', 'non verifie', 'not verified'];
                var verifyFailed = false;
                var visibleError = null;
                for (var vf = 0; vf < failKeys.length; vf++) {
                    if (bodyNorm.indexOf(failKeys[vf]) !== -1) {
                        verifyFailed = true;
                        visibleError = failKeys[vf];
                        break;
                    }
                }

                var siteCountdown = null;
                var timerMatch = bodyNorm.match(/(?:attendre|wait|prochaine|next|dans|in)\s*:?\s*(\d{1,3})\s*(?:s|sec|secondes|seconds)\b/);
                if (timerMatch && timerMatch[1]) {
                    siteCountdown = parseInt(timerMatch[1], 10);
                }

                return JSON.stringify({
                    balanceUsd: balanceUsd,
                    rewardUsd: rewardUsd,
                    accountHandle: accountHandle,
                    targetUrl: targetUrl,
                    taskType: taskType,
                    taskNetwork: taskNetwork,
                    hasVerifyButton: hasVerify,
                    hasSkipButton: hasSkip,
                    hasActionButton: hasAction,
                    hasOpenTaskButton: hasOpenTask,
                    hasLinkBelowCheckButton: hasLinkBelowCheck,
                    taskTitle: taskTitle,
                    isLoggedOutHint: isLoggedOut,
                    verifySucceededHint: verifySucceeded,
                    verifyFailedHint: verifyFailed,
                    noTasksHint: noTasks,
                    captchaOrLimitHint: captchaOrLimit,
                    siteCountdownSeconds: siteCountdown,
                    visibleErrorMessage: visibleError
                });
            } catch (e) {
                return JSON.stringify({ error: String(e) });
            }
        })();
        """.trimIndent()
    }

    fun buildClickTaskBelowFiltersScript(
        openTaskKeywords: List<String>,
        preferredNetwork: NetworkFilter = NetworkFilter.ALL,
        filterLabel: String = "",
        smoothScroll: Boolean = false
    ): String {
        val keysJson = json.encodeToString(
            (openTaskKeywords + listOf("commencer", "effectuer", "faire", "demarrer", "executer", "participer", "gagner", "voir", "ouvrir", "start")).distinct()
        )
        val netKeyword = when (preferredNetwork) {
            NetworkFilter.TIKTOK -> "tiktok"
            NetworkFilter.INSTAGRAM -> "instagram"
            NetworkFilter.TELEGRAM -> "telegram"
            NetworkFilter.ALL -> ""
        }
        val netJson = json.encodeToString(netKeyword)
        val filterLabelJson = json.encodeToString(filterLabel)
        val scrollBehavior = if (smoothScroll) "smooth" else "auto"

        return """
        (function() {
            try {
                var norm = function(s) {
                    return (s || '').toString().trim().toLowerCase()
                        .normalize('NFD').replace(/[\u0300-\u036f]/g, '');
                };
                var keys = $keysJson.map(norm);
                var prefNet = norm($netJson);
                var prefFilterLabel = norm($filterLabelJson);
                var filterAnchors = ['meilleure recompense', 'tous les types', 'tous les reseaux', 'instagram 20'];
                var filterLabels = ['tous les reseaux', 'tous les types', 'meilleure recompense', 'plus recente', 'filtrer', 'trier'];

                var isVisible = function(el) {
                    if (!el) return false;
                    var st = window.getComputedStyle(el);
                    if (st.display === 'none' || st.visibility === 'hidden' || parseFloat(st.opacity) === 0) return false;
                    var r = el.getBoundingClientRect();
                    return r.width > 6 && r.height > 6;
                };
                var isChromeEl = function(el) {
                    return !!(el.closest && el.closest('header, nav, footer, .footer, .navbar, [role="navigation"]'));
                };

                var filterBottomY = -1;
                var preferredBottomY = -1;
                var headers = document.querySelectorAll('select, button, a, span, label, p, h2, h3, h4, div');
                for (var h = 0; h < headers.length && h < 450; h++) {
                    var hel = headers[h];
                    if (!isVisible(hel)) continue;
                    var hr = hel.getBoundingClientRect();
                    if (hr.height > 92 || hr.bottom <= 10 || hr.bottom >= window.innerHeight * 0.78) continue;
                    var rawH = hel.tagName === 'SELECT' && hel.options && hel.selectedIndex >= 0
                        ? (hel.options[hel.selectedIndex].text || '')
                        : (hel.innerText || '');
                    var htxt = norm(rawH);
                    if (!htxt || htxt.length > 75) continue;
                    if (htxt.indexOf('meilleure recompense') !== -1) {
                        if (preferredBottomY < 0 || hr.bottom < preferredBottomY) {
                            preferredBottomY = hr.bottom;
                        }
                    } else {
                        for (var fa = 0; fa < filterAnchors.length; fa++) {
                            if (htxt.indexOf(filterAnchors[fa]) !== -1) {
                                if (filterBottomY < 0 || hr.bottom < filterBottomY) {
                                    filterBottomY = hr.bottom;
                                }
                                break;
                            }
                        }
                    }
                }
                if (preferredBottomY > 0) {
                    filterBottomY = preferredBottomY;
                }

                var minTop = filterBottomY > 0 ? Math.max(40, filterBottomY - 8) : 60;

                var isFilterControl = function(el, txt) {
                    if (!txt) return false;
                    if (el.tagName === 'SELECT') return true;
                    for (var fl = 0; fl < filterLabels.length; fl++) {
                        if (txt === filterLabels[fl] || (txt.length <= 36 && txt.indexOf(filterLabels[fl]) !== -1)) return true;
                    }
                    return false;
                };

                var extractRichCardText = function(el) {
                    var base = norm(el.innerText || el.value || el.getAttribute('aria-label') || '');
                    var icons = el.querySelectorAll ? el.querySelectorAll('svg, img, i, a, [aria-label], [data-icon]') : [];
                    var extra = [];
                    for (var ic = 0; ic < icons.length && ic < 12; ic++) {
                        var icon = icons[ic];
                        var info = (icon.getAttribute('aria-label') || '') + ' ' +
                            (icon.getAttribute('alt') || '') + ' ' +
                            (icon.getAttribute('src') || '') + ' ' +
                            (icon.getAttribute('href') || '') + ' ' +
                            (icon.getAttribute('data-icon') || '') + ' ' +
                            (icon.className && icon.className.toString ? icon.className.toString() : '');
                        if (info.trim()) extra.push(info);
                    }
                    return norm(base + ' ' + extra.join(' '));
                };

                var fireRealClick = function(el) {
                    el.scrollIntoView({ behavior: '$scrollBehavior', block: 'center' });
                    var prevOutline = el.style.outline;
                    el.style.outline = '2px solid #7C3AED';
                    setTimeout(function() { el.style.outline = prevOutline; }, 900);
                    var evOpts = { bubbles: true, cancelable: true, view: window };
                    try { el.dispatchEvent(new PointerEvent('pointerdown', evOpts)); } catch(_) {}
                    try { el.dispatchEvent(new MouseEvent('mousedown', evOpts)); } catch(_) {}
                    try { el.dispatchEvent(new PointerEvent('pointerup', evOpts)); } catch(_) {}
                    try { el.dispatchEvent(new MouseEvent('mouseup', evOpts)); } catch(_) {}
                    el.click();
                };

                var collectCandidates = function(minTopBoundary) {
                    var found = [];
                    var clickables = document.querySelectorAll('button, a, [role="button"], input[type="submit"], input[type="button"], [onclick], [tabindex]');
                    for (var i = 0; i < clickables.length; i++) {
                        var el = clickables[i];
                        if (!isVisible(el) || isChromeEl(el)) continue;
                        if (el.disabled || el.getAttribute('aria-disabled') === 'true') continue;
                        var rect = el.getBoundingClientRect();
                        var inModal = !!(el.closest && el.closest('[role="dialog"], .modal, [class*="modal"]'));
                        if (!inModal && rect.top < minTopBoundary) continue;
                        var txt = norm(el.innerText || el.value || el.getAttribute('aria-label') || '');
                        if (!txt || isFilterControl(el, txt)) continue;
                        if (txt.indexOf('verifier') !== -1 || txt.indexOf('annuler') !== -1) continue;

                        var matched = false;
                        for (var k = 0; k < keys.length; k++) {
                            if (keys[k] && (txt === keys[k] || (txt.length <= 48 && txt.indexOf(keys[k]) !== -1))) {
                                matched = true;
                                break;
                            }
                        }
                        if (matched) {
                            var card = el.closest ? (el.closest('li, article, tr, section, div') || el.parentElement) : el.parentElement;
                            var cardTxt = card ? extractRichCardText(card) : txt;
                            found.push({ el: el, top: rect.top, label: (el.innerText || el.value || '1ère tâche').trim(), cardTxt: cardTxt, priority: 1 });
                        }
                    }

                    // Fallback: clickable task card / row directly below "Tous les types - Meilleure récompense"
                    if (found.length === 0) {
                        var rewardRegex = /\x24\s*\d|\d+[.,]\d+\s*\x24|\d+\s*(?:pts|coins?|credits?)/i;
                        var taskCues = ["s'abonner", 'abonner', 'suivre', 'follow', 'commencer', 'effectuer', 'faire', 'demarrer', 'aimer', "j'aime", 'like', 'comment', 'voir', 'regarder', 'gagner', 'participer', 'tiktok', 'instagram', 'youtube', 'facebook', 'telegram', 'threads'];
                        var cards = document.querySelectorAll('li, article, tr, a, button, div, section');
                        for (var c = 0; c < cards.length && c < 420; c++) {
                            var cardEl = cards[c];
                            if (!isVisible(cardEl) || isChromeEl(cardEl)) continue;
                            var cr = cardEl.getBoundingClientRect();
                            if (cr.top < minTopBoundary || cr.height < 26 || cr.height > 290 || cr.width < 40) continue;
                            var ctxt = norm(cardEl.innerText || cardEl.getAttribute('aria-label') || '');
                            if (ctxt.length < 3 || ctxt.length > 360 || isFilterControl(cardEl, ctxt)) continue;
                            if (ctxt.indexOf('verifier') !== -1 || ctxt.indexOf('annuler') !== -1) continue;

                            // Skip outer wrapper divs that contain multiple nested cards/buttons
                            if (cardEl.tagName === 'DIV' || cardEl.tagName === 'SECTION') {
                                var nestedButtons = cardEl.querySelectorAll('button, a, [role="button"]');
                                if (nestedButtons && nestedButtons.length > 3 && cr.height > 160) continue;
                            }

                            var hasCue = rewardRegex.test(ctxt);
                            if (!hasCue) {
                                for (var tc = 0; tc < taskCues.length; tc++) {
                                    if (ctxt.indexOf(taskCues[tc]) !== -1) { hasCue = true; break; }
                                }
                            }
                            if (!hasCue) {
                                var cStyle = window.getComputedStyle(cardEl);
                                if (cStyle.cursor === 'pointer' && cr.width >= 120 && ctxt.length >= 6) {
                                    hasCue = true;
                                }
                            }
                            if (hasCue) {
                                var innerBtn = cardEl.querySelector ? cardEl.querySelector('button, a, [role="button"], [onclick]') : null;
                                var targetEl = (innerBtn && isVisible(innerBtn)) ? innerBtn : cardEl;
                                var lbl = (targetEl.innerText || targetEl.getAttribute('aria-label') || cardEl.innerText || '1ère tâche').trim().split('\n')[0].slice(0, 40);
                                found.push({
                                    el: targetEl,
                                    top: cr.top,
                                    label: lbl || '1ère tâche',
                                    cardTxt: extractRichCardText(cardEl),
                                    priority: 2
                                });
                            }
                        }
                    }
                    return found;
                };

                var candidates = collectCandidates(minTop);
                if (candidates.length === 0 && minTop > 70) {
                    candidates = collectCandidates(60);
                }

                if (candidates.length > 0) {
                    candidates.sort(function(a, b) {
                        if (Math.abs(a.top - b.top) > 14) return a.top - b.top;
                        return a.priority - b.priority;
                    });
                    var chosen = candidates[0];
                    if (prefNet && candidates.length > 1) {
                        var knownNets = ['tiktok', 'instagram', 'telegram', 'youtube', 'facebook'];
                        var topExplicitOther = false;
                        for (var kn = 0; kn < knownNets.length; kn++) {
                            if (knownNets[kn] !== prefNet && candidates[0].cardTxt.indexOf(knownNets[kn]) !== -1) {
                                topExplicitOther = true;
                                break;
                            }
                        }
                        if (candidates[0].cardTxt.indexOf(prefNet) === -1 && topExplicitOther) {
                            for (var p = 1; p < candidates.length; p++) {
                                if (candidates[p].cardTxt.indexOf(prefNet) !== -1) {
                                    chosen = candidates[p];
                                    break;
                                }
                            }
                        }
                    }
                    fireRealClick(chosen.el);
                    return JSON.stringify({ clicked: true, label: chosen.label });
                }
                return JSON.stringify({ clicked: false });
            } catch (err) {
                return JSON.stringify({ clicked: false, error: String(err) });
            }
        })();
        """.trimIndent()
    }

    fun buildClickLinkBelowGreenCheckScript(
        targetUrlPattern: String = "",
        smoothScroll: Boolean = false
    ): String {
        val patternJson = json.encodeToString(targetUrlPattern)
        val scrollBehavior = if (smoothScroll) "smooth" else "auto"
        return """
        (function() {
            try {
                var norm = function(s) {
                    return (s || '').toString().trim().toLowerCase()
                        .normalize('NFD').replace(/[\u0300-\u036f]/g, '');
                };
                var pattern = norm($patternJson);
                var isVisible = function(el) {
                    if (!el) return false;
                    var st = window.getComputedStyle(el);
                    if (st.display === 'none' || st.visibility === 'hidden' || parseFloat(st.opacity) === 0) return false;
                    var r = el.getBoundingClientRect();
                    return r.width > 4 && r.height > 4;
                };
                var isChromeEl = function(el) {
                    return !!(el.closest && el.closest('header, nav, footer, .footer, .navbar, [role="navigation"]'));
                };
                var fireRealClick = function(el) {
                    el.scrollIntoView({ behavior: '$scrollBehavior', block: 'center' });
                    var evOpts = { bubbles: true, cancelable: true, view: window };
                    try { el.dispatchEvent(new PointerEvent('pointerdown', evOpts)); } catch(_) {}
                    try { el.dispatchEvent(new MouseEvent('mousedown', evOpts)); } catch(_) {}
                    try { el.dispatchEvent(new PointerEvent('pointerup', evOpts)); } catch(_) {}
                    try { el.dispatchEvent(new MouseEvent('mouseup', evOpts)); } catch(_) {}
                    el.click();
                };

                if (pattern) {
                    var directLinks = document.querySelectorAll('a[href]');
                    for (var dl = 0; dl < directLinks.length; dl++) {
                        var dlEl = directLinks[dl];
                        if (!isVisible(dlEl) || isChromeEl(dlEl)) continue;
                        var dlHref = norm(dlEl.href || dlEl.getAttribute('href') || '');
                        if (dlHref.indexOf(pattern) !== -1) {
                            fireRealClick(dlEl);
                            return JSON.stringify({ clicked: true, label: (dlEl.innerText || dlEl.href || 'Lien').trim() });
                        }
                    }
                }

                var bodyNorm = norm((document.body && document.body.innerText) ? document.body.innerText : '');
                var hasConfirmBox = bodyNorm.indexOf('confirmer ton abonnement') !== -1 ||
                    bodyNorm.indexOf('confirmer votre abonnement') !== -1 ||
                    bodyNorm.indexOf('annuler la tache') !== -1 ||
                    bodyNorm.indexOf('verifier mon abonnement') !== -1;

                var checkTopY = -1;
                var checkCandidates = document.querySelectorAll('svg, i, span, div');
                for (var cc = 0; cc < checkCandidates.length && cc < 280; cc++) {
                    var cel = checkCandidates[cc];
                    if (!isVisible(cel) || isChromeEl(cel)) continue;
                    var inMod = !!(cel.closest && cel.closest('[role="dialog"], .modal, [class*="modal"], [class*="dialog"]'));
                    if (!hasConfirmBox && !inMod) continue;
                    var cls = norm(cel.className && cel.className.toString ? cel.className.toString() : '');
                    var dataIcon = norm(cel.getAttribute('data-icon') || cel.getAttribute('aria-label') || '');
                    var txtC = (cel.innerText || '').trim();
                    var isCheckBadge = txtC === '✓' || txtC === '✔' || txtC === '✅' ||
                        cls.indexOf('check') !== -1 || dataIcon.indexOf('check') !== -1;
                    if (isCheckBadge && cls.indexOf('btn-') === -1 && cel.tagName !== 'BUTTON') {
                        var crect = cel.getBoundingClientRect();
                        if (crect.top > 40) {
                            checkTopY = crect.bottom;
                            break;
                        }
                    }
                }
                if (checkTopY <= 0 && !hasConfirmBox) return JSON.stringify({ clicked: false });

                var clickables = document.querySelectorAll('a[href], button, [role="button"], [onclick]');
                var matches = [];
                for (var i = 0; i < clickables.length; i++) {
                    var el = clickables[i];
                    if (!isVisible(el) || isChromeEl(el)) continue;
                    var rect = el.getBoundingClientRect();
                    if (checkTopY > 0 && (rect.top < checkTopY - 14 || rect.top > checkTopY + 280)) continue;
                    if (checkTopY <= 0 && rect.top < 70) continue;
                    var txt = norm(el.innerText || el.value || el.getAttribute('aria-label') || '');
                    var href = norm(el.href || el.getAttribute('href') || '');
                    if (txt.indexOf('verifier') !== -1 || txt.indexOf('annuler') !== -1 || txt.indexOf('passer') !== -1 || txt.indexOf('commencer') !== -1) continue;
                    if (href.indexOf('http') !== -1 || href.indexOf('/go') !== -1 || href.indexOf('/redirect') !== -1 ||
                        txt.indexOf('http') !== -1 || txt.indexOf('ouvrir') !== -1 || txt.indexOf('lien') !== -1 ||
                        txt.indexOf('tiktok') !== -1 || txt.indexOf('instagram') !== -1 || txt.indexOf('@') === 0 || txt.indexOf('acceder') !== -1) {
                        matches.push({ el: el, top: rect.top, label: (el.innerText || el.href || 'Lien').trim() });
                    }
                }
                if (matches.length > 0) {
                    matches.sort(function(a, b) { return a.top - b.top; });
                    var chosen = matches[0];
                    fireRealClick(chosen.el);
                    return JSON.stringify({ clicked: true, label: chosen.label });
                }
                return JSON.stringify({ clicked: false });
            } catch (err) {
                return JSON.stringify({ clicked: false, error: String(err) });
            }
        })();
        """.trimIndent()
    }

    fun buildInspectAndActOnTargetScript(
        taskType: TaskActionType,
        followKeywords: List<String>,
        likeKeywords: List<String>,
        autoAct: Boolean,
        smoothScroll: Boolean = false
    ): String {
        val followJson = json.encodeToString(followKeywords)
        val likeJson = json.encodeToString(likeKeywords)
        val isLikeTask = taskType == TaskActionType.LIKE
        val scrollBehavior = if (smoothScroll) "smooth" else "auto"

        return """
        (function() {
            try {
                var bodyText = (document.body && document.body.innerText) ? document.body.innerText : '';
                var norm = function(s) {
                    return (s || '').toString().trim().toLowerCase()
                        .normalize('NFD').replace(/[\u0300-\u036f]/g, '');
                };
                var bodyNorm = norm(bodyText);
                var hrefNorm = norm(location.href);

                if (bodyNorm.length < 15) {
                    return JSON.stringify({ isLoaded: false });
                }

                var brokenKeys = [
                    "cette page n'est pas disponible",
                    "sorry, this page isn't available",
                    "page introuvable",
                    "page not found",
                    "user not found",
                    "utilisateur introuvable",
                    "impossible de trouver ce compte",
                    "couldn't find this account",
                    "video currently unavailable",
                    "video actuellement indisponible",
                    "this account doesn't exist",
                    "compte suspendu",
                    "account suspended",
                    "contenu indisponible",
                    "link may be broken"
                ];
                for (var b = 0; b < brokenKeys.length; b++) {
                    if (bodyNorm.indexOf(brokenKeys[b]) !== -1) {
                        return JSON.stringify({
                            isLoaded: true,
                            isBrokenOrUnavailable: true,
                            reason: brokenKeys[b]
                        });
                    }
                }

                var isVisible = function(el) {
                    if (!el) return false;
                    var style = window.getComputedStyle(el);
                    if (style.display === 'none' || stHidden(style)) return false;
                    var rect = el.getBoundingClientRect();
                    return rect.width > 4 && rect.height > 4;
                };
                function stHidden(style) {
                    return style.visibility === 'hidden' || parseFloat(style.opacity) === 0;
                }
                var isNavChrome = function(el) {
                    if (!el || !el.closest) return false;
                    return !!el.closest('nav, [role="navigation"], [data-e2e="nav-following"], [data-e2e="nav-foryou"]');
                };
                var fireRealClick = function(el) {
                    el.scrollIntoView({ behavior: '$scrollBehavior', block: 'center' });
                    var prevOutline = el.style.outline;
                    el.style.outline = '2px solid #7C3AED';
                    setTimeout(function() { el.style.outline = prevOutline; }, 900);
                    var evOpts = { bubbles: true, cancelable: true, view: window };
                    try { el.dispatchEvent(new PointerEvent('pointerdown', evOpts)); } catch(_) {}
                    try { el.dispatchEvent(new MouseEvent('mousedown', evOpts)); } catch(_) {}
                    try { el.dispatchEvent(new PointerEvent('pointerup', evOpts)); } catch(_) {}
                    try { el.dispatchEvent(new MouseEvent('mouseup', evOpts)); } catch(_) {}
                    el.click();
                };

                // Dismiss cookie banners or "Continue on web" prompts on TikTok/IG mobile before acting
                var dismissKeys = [
                    'autoriser tous les cookies', 'allow all cookies', 'accept all', 'tout accepter',
                    'accepter les cookies', 'continuer sur le web', 'continue on web',
                    "continuer en tant qu'invite", 'continue as guest', 'not now', 'plus tard'
                ];
                var allBtns = document.querySelectorAll('button, [role="button"], a');
                for (var db = 0; db < allBtns.length; db++) {
                    var bel = allBtns[db];
                    if (!isVisible(bel)) continue;
                    var btxt = norm(bel.innerText || bel.getAttribute('aria-label') || '');
                    if (!btxt || btxt.length > 48) continue;
                    for (var dk = 0; dk < dismissKeys.length; dk++) {
                        if (btxt === dismissKeys[dk] || btxt.indexOf(dismissKeys[dk]) !== -1) {
                            fireRealClick(bel);
                            break;
                        }
                    }
                }

                var followKeys = $followJson.map(norm);
                var likeKeys = $likeJson.map(norm);
                var alreadyFollowKeys = ['suivi', 'suivi(e)', 'suivie', 'following', 'abonne', 'abonne(e)', 'subscribed', 'demande', 'requested', 'amis', 'friends'];
                var alreadyLikeKeys = ["je n'aime plus", 'unlike', 'retirer le j\'aime'];

                // Direct TikTok data-e2e Follow button priority before checking generic login wall
                if (!$isLikeTask) {
                    var ttFollowBtn = document.querySelector('[data-e2e="follow-button"]');
                    if (ttFollowBtn && isVisible(ttFollowBtn)) {
                        var ttTxt = norm(ttFollowBtn.innerText || ttFollowBtn.getAttribute('aria-label') || '');
                        for (var taf = 0; taf < alreadyFollowKeys.length; taf++) {
                            if (ttTxt === alreadyFollowKeys[taf]) {
                                return JSON.stringify({ isLoaded: true, isAlreadyCompleted: true, reason: ttTxt });
                            }
                        }
                        if ($autoAct) {
                            fireRealClick(ttFollowBtn);
                            return JSON.stringify({
                                isLoaded: true,
                                hasActionButton: true,
                                clickedActionLabel: (ttFollowBtn.innerText || 'Suivre').trim()
                            });
                        }
                    }
                }

                // Detect in-page login wall modal on TikTok / Instagram mobile
                var isLoginOverlay = bodyNorm.indexOf('se connecter a tiktok') !== -1 ||
                    bodyNorm.indexOf('log in to tiktok') !== -1 ||
                    bodyNorm.indexOf('connectez-vous a instagram') !== -1 ||
                    bodyNorm.indexOf('log in to instagram') !== -1 ||
                    bodyNorm.indexOf('connectez-vous pour continuer') !== -1;
                if (isLoginOverlay) {
                    return JSON.stringify({
                        isLoaded: true,
                        isLoginRequired: true,
                        reason: 'login_modal'
                    });
                }

                var clickables = document.querySelectorAll('button, [role="button"], a, input[type="submit"], input[type="button"]');
                var hasActionBtn = false;

                if ($isLikeTask) {
                    // Check if already liked via aria-label / aria-pressed
                    var ariaEls = document.querySelectorAll('[aria-label], [aria-pressed="true"], [data-e2e="like-icon"], [data-e2e="browse-like-icon"]');
                    for (var al = 0; al < ariaEls.length; al++) {
                        var ael = ariaEls[al];
                        var ariaTxt = norm(ael.getAttribute('aria-label') || '');
                        if (ael.getAttribute('aria-pressed') === 'true' && (ariaTxt.indexOf('like') !== -1 || ariaTxt.indexOf('aime') !== -1)) {
                            return JSON.stringify({ isLoaded: true, isAlreadyCompleted: true, reason: 'already_liked' });
                        }
                        for (var ul = 0; ul < alreadyLikeKeys.length; ul++) {
                            if (ariaTxt.indexOf(alreadyLikeKeys[ul]) !== -1) {
                                return JSON.stringify({ isLoaded: true, isAlreadyCompleted: true, reason: 'already_liked' });
                            }
                        }
                    }

                    // Try clicking Like button / TikTok data-e2e like icon / SVG parent
                    var likeTargets = document.querySelectorAll('[data-e2e="like-icon"], [data-e2e="browse-like-icon"], [data-e2e="video-like"], button, [role="button"], svg[aria-label]');
                    for (var lt = 0; lt < likeTargets.length; lt++) {
                        var el = likeTargets[lt];
                        if (isNavChrome(el)) continue;
                        var label = norm(el.getAttribute('aria-label') || el.innerText || '');
                        var isDataE2eLike = el.getAttribute('data-e2e') && el.getAttribute('data-e2e').indexOf('like') !== -1;
                        if (!label && !isDataE2eLike) continue;
                        var isUnlike = false;
                        for (var u = 0; u < alreadyLikeKeys.length; u++) {
                            if (label.indexOf(alreadyLikeKeys[u]) !== -1) { isUnlike = true; break; }
                        }
                        if (isUnlike) continue;
                        var matchedLike = isDataE2eLike;
                        if (!matchedLike) {
                            for (var lk = 0; lk < likeKeys.length; lk++) {
                                if (likeKeys[lk] && (label === likeKeys[lk] || label.indexOf(likeKeys[lk]) !== -1)) {
                                    matchedLike = true;
                                    break;
                                }
                            }
                        }
                        if (matchedLike) {
                            var clickable = el.closest ? (el.closest('button, [role="button"]') || el) : el;
                            if (!isVisible(clickable)) continue;
                            hasActionBtn = true;
                            if ($autoAct) {
                                fireRealClick(clickable);
                                return JSON.stringify({
                                    isLoaded: true,
                                    hasActionButton: true,
                                    clickedActionLabel: (clickable.getAttribute('aria-label') || clickable.innerText || 'Like').trim()
                                });
                            }
                        }
                    }
                } else {
                    // FOLLOW / SUBSCRIBE flow
                    var excludes = ['following', 'abonne(e)', 'unfollow', 'se desabonner', 'requested', 'demande', 'suivi(e)', 'suivie', 'abonnements', 'followers', 'abonnes'];
                    for (var i = 0; i < clickables.length; i++) {
                        var el = clickables[i];
                        if (!isVisible(el) || isNavChrome(el)) continue;
                        var txt = norm(el.innerText || el.value || el.getAttribute('aria-label') || '');
                        if (!txt) continue;

                        // Check if already following (never match plain anchor links in top nav)
                        if (el.tagName !== 'A') {
                            for (var af = 0; af < alreadyFollowKeys.length; af++) {
                                if (txt === alreadyFollowKeys[af]) {
                                    return JSON.stringify({ isLoaded: true, isAlreadyCompleted: true, reason: txt });
                                }
                            }
                        }

                        var excluded = false;
                        for (var e = 0; e < excludes.length; e++) {
                            if (txt === excludes[e] || (excludes[e].length >= 5 && txt.indexOf(excludes[e]) !== -1)) {
                                excluded = true;
                                break;
                            }
                        }
                        if (excluded) continue;

                        for (var fk = 0; fk < followKeys.length; fk++) {
                            if (followKeys[fk] && (txt === followKeys[fk] || (txt.length <= 24 && txt.indexOf(followKeys[fk]) !== -1))) {
                                hasActionBtn = true;
                                if ($autoAct) {
                                    fireRealClick(el);
                                    return JSON.stringify({
                                        isLoaded: true,
                                        hasActionButton: true,
                                        clickedActionLabel: (el.innerText || el.value || el.getAttribute('aria-label') || 'Suivre').trim()
                                    });
                                }
                            }
                        }
                    }
                }

                var hasPassword = !!document.querySelector('input[type="password"]');
                var isLoginPage = hrefNorm.indexOf('/accounts/login') !== -1 || hrefNorm.indexOf('/login') !== -1 || (hasPassword && !hasActionBtn);
                if (isLoginPage) {
                    return JSON.stringify({
                        isLoaded: true,
                        isLoginRequired: true,
                        reason: 'login_required'
                    });
                }

                return JSON.stringify({
                    isLoaded: true,
                    hasActionButton: hasActionBtn
                });
            } catch (err) {
                return JSON.stringify({ isLoaded: false, reason: String(err) });
            }
        })();
        """.trimIndent()
    }

    fun buildClickButtonByKeywordsScript(
        keywords: List<String>,
        excludeSubstrings: List<String> = listOf("following", "abonne(e)", "abonné", "unfollow", "se désabonner", "suivi(e)"),
        smoothScroll: Boolean = false
    ): String {
        val keysJson = json.encodeToString(keywords)
        val exclJson = json.encodeToString(excludeSubstrings)
        val scrollBehavior = if (smoothScroll) "smooth" else "auto"
        return """
        (function() {
            try {
                var norm = function(s) {
                    return (s || '').toString().trim().toLowerCase()
                        .normalize('NFD').replace(/[\u0300-\u036f]/g, '');
                };
                var keys = $keysJson.map(norm);
                var excludes = $exclJson.map(norm);
                var clickables = document.querySelectorAll('button, a, [role="button"], input[type="submit"], input[type="button"]');
                for (var i = 0; i < clickables.length; i++) {
                    var el = clickables[i];
                    if (el.disabled || el.getAttribute('aria-disabled') === 'true') continue;
                    var style = window.getComputedStyle(el);
                    if (style.display === 'none' || style.visibility === 'hidden' || parseFloat(style.opacity) === 0) continue;
                    var rect = el.getBoundingClientRect();
                    if (rect.width < 4 || rect.height < 4) continue;
                    var txt = norm(el.innerText || el.value || el.getAttribute('aria-label') || '');
                    if (!txt) continue;

                    var excluded = false;
                    for (var e = 0; e < excludes.length; e++) {
                        if (excludes[e] && txt.indexOf(excludes[e]) !== -1) { excluded = true; break; }
                    }
                    if (excluded) continue;

                    for (var k = 0; k < keys.length; k++) {
                        if (keys[k] && (txt === keys[k] || txt.indexOf(keys[k]) !== -1)) {
                            el.scrollIntoView({ behavior: '$scrollBehavior', block: 'center' });
                            var prevOutline = el.style.outline;
                            el.style.outline = '2px solid #7C3AED';
                            setTimeout(function() { el.style.outline = prevOutline; }, 900);
                            var evOpts = { bubbles: true, cancelable: true, view: window };
                            try { el.dispatchEvent(new PointerEvent('pointerdown', evOpts)); } catch(_) {}
                            try { el.dispatchEvent(new MouseEvent('mousedown', evOpts)); } catch(_) {}
                            try { el.dispatchEvent(new PointerEvent('pointerup', evOpts)); } catch(_) {}
                            try { el.dispatchEvent(new MouseEvent('mouseup', evOpts)); } catch(_) {}
                            el.click();
                            return JSON.stringify({ clicked: true, label: (el.innerText || el.value || el.getAttribute('aria-label') || '').trim() });
                        }
                    }
                }
                return JSON.stringify({ clicked: false });
            } catch (err) {
                return JSON.stringify({ clicked: false, error: String(err) });
            }
        })();
        """.trimIndent()
    }

    fun buildClickVerifyAboveCancelScript(
        verifyKeywords: List<String>,
        smoothScroll: Boolean = false
    ): String {
        val keysJson = json.encodeToString(
            (listOf("Vérifier mon abonnement", "Verifier mon abonnement") + verifyKeywords).distinct()
        )
        val scrollBehavior = if (smoothScroll) "smooth" else "auto"
        return """
        (function() {
            try {
                var norm = function(s) {
                    return (s || '').toString().trim().toLowerCase()
                        .normalize('NFD').replace(/[\u0300-\u036f]/g, '');
                };
                var keys = $keysJson.map(norm);
                var isVisible = function(el) {
                    if (!el) return false;
                    var st = window.getComputedStyle(el);
                    if (st.display === 'none' || st.visibility === 'hidden' || parseFloat(st.opacity) === 0) return false;
                    var r = el.getBoundingClientRect();
                    return r.width > 4 && r.height > 4;
                };
                var isChromeEl = function(el) {
                    return !!(el.closest && el.closest('header, nav, footer, .footer, .navbar, [role="navigation"]'));
                };
                var fireRealClick = function(el) {
                    el.scrollIntoView({ behavior: '$scrollBehavior', block: 'center' });
                    var prevOutline = el.style.outline;
                    el.style.outline = '2px solid #10B981';
                    setTimeout(function() { el.style.outline = prevOutline; }, 900);
                    var evOpts = { bubbles: true, cancelable: true, view: window };
                    try { el.dispatchEvent(new PointerEvent('pointerdown', evOpts)); } catch(_) {}
                    try { el.dispatchEvent(new MouseEvent('mousedown', evOpts)); } catch(_) {}
                    try { el.dispatchEvent(new PointerEvent('pointerup', evOpts)); } catch(_) {}
                    try { el.dispatchEvent(new MouseEvent('mouseup', evOpts)); } catch(_) {}
                    el.click();
                };

                // Locate "Confirmer ton abonnement" box and "Annuler la tâche / Le lien ne marche pas" below it
                var cancelTopY = -1;
                var confirmRect = null;
                var allEls = document.querySelectorAll('button, a, span, div, p, h2, h3, h4, label');
                for (var i = 0; i < allEls.length && i < 500; i++) {
                    var el = allEls[i];
                    if (!isVisible(el) || isChromeEl(el)) continue;
                    var t = norm(el.innerText || '');
                    if (!t || t.length > 90) continue;
                    if (cancelTopY < 0 && (t.indexOf('annuler la tache') !== -1 || t.indexOf('le lien ne marche pas') !== -1 || t.indexOf('le lien ne fonctionne pas') !== -1)) {
                        cancelTopY = el.getBoundingClientRect().top;
                    }
                    if (!confirmRect && (t.indexOf('confirmer ton abonnement') !== -1 || t.indexOf('confirmer votre abonnement') !== -1)) {
                        var box = el.closest ? (el.closest('div, section, article') || el.parentElement) : el.parentElement;
                        confirmRect = (box || el).getBoundingClientRect();
                    }
                }

                var candidates = [];
                var clickEls = document.querySelectorAll('button, a, [role="button"], input[type="submit"], input[type="button"], [onclick], span, div');
                for (var c = 0; c < clickEls.length && c < 550; c++) {
                    var cel = clickEls[c];
                    if (!isVisible(cel) || isChromeEl(cel)) continue;
                    if (cel.disabled || cel.getAttribute('aria-disabled') === 'true') continue;
                    var txt = norm(cel.innerText || cel.value || cel.getAttribute('aria-label') || '');
                    if (!txt || txt.length > 60) continue;
                    if (txt.indexOf('annuler') !== -1 || txt.indexOf('ne marche pas') !== -1 || txt.indexOf('ne fonctionne pas') !== -1 || txt.indexOf('confirmer ton abonnement') !== -1) continue;

                    var matched = false;
                    for (var k = 0; k < keys.length; k++) {
                        if (keys[k] && (txt === keys[k] || txt.indexOf(keys[k]) !== -1)) {
                            matched = true;
                            break;
                        }
                    }
                    if (!matched) continue;

                    var r = cel.getBoundingClientRect();
                    var score = 0;
                    if (txt.indexOf('verifier mon abonnement') !== -1) score += 100;
                    if (cancelTopY > 0 && r.bottom <= cancelTopY + 12 && r.top >= cancelTopY - 260) score += 60;
                    if (confirmRect && r.top >= confirmRect.top - 12 && r.bottom <= confirmRect.bottom + 80) score += 40;
                    if (cel.tagName === 'BUTTON' || cel.tagName === 'A' || cel.getAttribute('role') === 'button') score += 20;
                    candidates.push({ el: cel, score: score, label: (cel.innerText || cel.value || 'Vérifier mon abonnement').trim() });
                }

                if (candidates.length > 0) {
                    candidates.sort(function(a, b) { return b.score - a.score; });
                    var chosen = candidates[0];
                    fireRealClick(chosen.el);
                    return JSON.stringify({ clicked: true, label: chosen.label });
                }

                // Structural fallback: clickable button/link directly above "Annuler la tâche / Le lien ne marche pas" inside "Confirmer ton abonnement"
                if (cancelTopY > 0) {
                    var minTop = confirmRect ? (confirmRect.top - 8) : (cancelTopY - 260);
                    var structCandidates = [];
                    var structEls = document.querySelectorAll('button, a, [role="button"], input[type="submit"], [onclick], span, p');
                    for (var sc = 0; sc < structEls.length && sc < 500; sc++) {
                        var sel = structEls[sc];
                        if (!isVisible(sel) || isChromeEl(sel)) continue;
                        var stxt = norm(sel.innerText || sel.value || sel.getAttribute('aria-label') || '');
                        if (!stxt || stxt.length > 55) continue;
                        if (stxt.indexOf('annuler') !== -1 || stxt.indexOf('ne marche pas') !== -1 || stxt.indexOf('ne fonctionne pas') !== -1 || stxt.indexOf('confirmer ton abonnement') !== -1) continue;
                        var sr = sel.getBoundingClientRect();
                        if (sr.top >= minTop && sr.bottom <= cancelTopY + 8 && sr.height <= 90) {
                            var isControl = (sel.tagName === 'BUTTON' || sel.tagName === 'A' || sel.getAttribute('role') === 'button' || sel.tagName === 'INPUT') ? 1000 : 0;
                            structCandidates.push({ el: sel, score: isControl + sr.bottom, label: (sel.innerText || 'Vérifier').trim() });
                        }
                    }
                    if (structCandidates.length > 0) {
                        structCandidates.sort(function(a, b) { return b.score - a.score; });
                        fireRealClick(structCandidates[0].el);
                        return JSON.stringify({ clicked: true, label: structCandidates[0].label });
                    }
                }

                return JSON.stringify({ clicked: false });
            } catch (err) {
                return JSON.stringify({ clicked: false, error: String(err) });
            }
        })();
        """.trimIndent()
    }

    fun buildScrollToTaskScript(smoothScroll: Boolean = false): String {
        val scrollBehavior = if (smoothScroll) "smooth" else "auto"
        return """
        (function() {
            try {
                var targets = document.querySelectorAll('button, a, [role="button"]');
                for (var i = 0; i < targets.length; i++) {
                    var t = (targets[i].innerText || '').toLowerCase();
                    if (t.indexOf('vérifier') !== -1 || t.indexOf('verifier') !== -1 || t.indexOf('suivre') !== -1 || t.indexOf('verify') !== -1 || t.indexOf('ouvrir') !== -1) {
                        targets[i].scrollIntoView({ behavior: '$scrollBehavior', block: 'center' });
                        return 'scrolled';
                    }
                }
                window.scrollBy({ top: 220, behavior: '$scrollBehavior' });
                return 'scrolled_by';
            } catch (e) {
                return 'err';
            }
        })();
        """.trimIndent()
    }
}
