/*
 * Bansify Safe Cookie Banner Auto-Reject Guard (opt-in, OFF by default).
 *
 * Strict login/auth safety guarantees:
 * 1. Runs ONLY when the user explicitly turns on "Safe cookie banner reject".
 * 2. Hard-skips authentication, OAuth, SSO, password, OTP, banking, checkout,
 *    and any ETP-bypassed host so login flows and payment pages can never break.
 * 3. Never deletes cookies or mutates localStorage/sessionStorage.
 * 4. Clicks ONLY explicit "Reject all" / "Necessary only" buttons from well-known
 *    CMP frameworks — never clicks Accept, and never forcefully hides an overlay
 *    without clicking a real reject button (avoiding scroll-lock bugs).
 */
(function () {
  "use strict";

  const AUTH_OR_PAYMENT_HOST_RE =
    /(^|\.)(accounts|login|signin|sign-in|auth|oauth|sso|id|identity|passport|secure|checkout|pay|payments|billing|bank|banking)\./i;
  const AUTH_OR_PAYMENT_DOMAIN_RE =
    /(^|\.)(stripe\.com|paypal\.com|razorpay\.com|paytm\.com|upi\.|advisory\.|plaid\.com|okta\.com|auth0\.com|login\.microsoftonline\.com|appleid\.apple\.com)$/i;
  const AUTH_PATH_RE =
    /\/(login|signin|sign-in|signup|sign-up|auth|oauth|sso|authorize|consent|checkout|payment|billing|verify|2fa|mfa|otp|passkey|webauthn)(\/|$|\?)/i;

  // Explicitly scoped reject-all / decline-only selectors for major CMPs.
  const SAFE_REJECT_SELECTORS = [
    "#onetrust-reject-all-handler",
    "#CybotCookiebotDialogBodyButtonDecline",
    "#CybotCookiebotDialogBodyLevelButtonLevelOptinDeclineAll",
    "#didomi-notice-disagree-button",
    ".qc-cmp2-summary-buttons button[mode='secondary']",
    "button[data-testid='reject-button']",
    "button[data-testid='cookie-policy-dialog-reject-button']",
    "button[data-cookiebanner='accept_only_essential_button']",
    "button.osano-cm-denyAll",
    "button.cmplz-deny",
    "button#wt-cli-reject-btn",
    "button#reject-cookies",
    "button.cookie-reject-all"
  ];

  let enabled = false;
  let bypassedHosts = Object.create(null);
  let hasClickedOnce = false;
  let timerId = null;

  function cleanHost(raw) {
    return String(raw || "").trim().toLowerCase().replace(/^www\./, "");
  }

  function isSensitivePage() {
    try {
      const host = cleanHost(location.hostname);
      const path = String(location.pathname || "").toLowerCase();
      if (!host) return true;
      if (Object.prototype.hasOwnProperty.call(bypassedHosts, host) && bypassedHosts[host]) {
        return true;
      }
      if (AUTH_OR_PAYMENT_HOST_RE.test(host) || AUTH_OR_PAYMENT_DOMAIN_RE.test(host)) {
        return true;
      }
      if (AUTH_PATH_RE.test(path)) {
        return true;
      }
      if (document.querySelector("input[type='password'], input[autocomplete='one-time-code']")) {
        return true;
      }
    } catch (_) {
      return true;
    }
    return false;
  }

  function isElementVisible(el) {
    if (!el || typeof el.getBoundingClientRect !== "function") return false;
    const rect = el.getBoundingClientRect();
    if (rect.width <= 0 || rect.height <= 0) return false;
    const style = window.getComputedStyle(el);
    return style.display !== "none" && style.visibility !== "hidden" && Number(style.opacity || "1") > 0.05;
  }

  function trySafeRejectOnce() {
    if (!enabled || hasClickedOnce) return;
    if (isSensitivePage()) return;
    for (let i = 0; i < SAFE_REJECT_SELECTORS.length; i++) {
      let btn = null;
      try {
        btn = document.querySelector(SAFE_REJECT_SELECTORS[i]);
      } catch (_) {
        continue;
      }
      if (btn && isElementVisible(btn)) {
        const label = String(btn.innerText || btn.getAttribute("aria-label") || "").toLowerCase();
        // Double-safety: never accidentally trigger a button whose label suggests Accept/Allow/Login.
        if (/\b(accept|allow|agree|continue|sign in|log in|submit)\b/i.test(label) &&
            !/\b(reject|decline|deny|necessary|essential)\b/i.test(label)) {
          continue;
        }
        hasClickedOnce = true;
        try {
          btn.click();
        } catch (_) {}
        return;
      }
    }
  }

  function scheduleAttempts() {
    if (!enabled || hasClickedOnce) return;
    if (timerId) clearTimeout(timerId);
    const delays = [600, 1800, 3600];
    let step = 0;
    const run = () => {
      if (!enabled || hasClickedOnce || step >= delays.length) return;
      trySafeRejectOnce();
      step += 1;
      if (!hasClickedOnce && step < delays.length) {
        timerId = setTimeout(run, delays[step]);
      }
    };
    timerId = setTimeout(run, delays[0]);
  }

  try {
    browser.runtime.onMessage.addListener((msg) => {
      if (!msg || typeof msg !== "object") return;
      if (msg.type === "apply_cookie_banner_guard") {
        enabled = Boolean(msg.enabled);
        const nextBypass = Object.create(null);
        if (Array.isArray(msg.bypassedHosts)) {
          msg.bypassedHosts.forEach((h) => {
            const c = cleanHost(h);
            if (c) nextBypass[c] = true;
          });
        }
        bypassedHosts = nextBypass;
        if (enabled) scheduleAttempts();
      }
    });
  } catch (_) {}

  try {
    browser.runtime
      .sendMessage({ type: "get_cookie_banner_guard_state" })
      .then((res) => {
        if (res && typeof res === "object") {
          enabled = Boolean(res.enabled);
          const nextBypass = Object.create(null);
          if (Array.isArray(res.bypassedHosts)) {
            res.bypassedHosts.forEach((h) => {
              const c = cleanHost(h);
              if (c) nextBypass[c] = true;
            });
          }
          bypassedHosts = nextBypass;
          if (enabled) scheduleAttempts();
        }
      })
      .catch(() => {});
  } catch (_) {}
})();
