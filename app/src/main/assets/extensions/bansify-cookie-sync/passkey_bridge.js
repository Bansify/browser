/*
 * Bansify Built-In Passkey Vault Bridge (GeckoView WebExtension, document_start, top-frame only).
 *
 * Uses Gecko's privileged `wrappedJSObject` / `exportFunction` / `cloneInto` APIs so strict
 * site CSPs (like GitHub's) never block it.
 *
 * Security boundaries:
 * - Strictly top-level frame (`window.top === window.self`).
 * - Strictly WebAuthn secure contexts (`https://` or loopback `http://localhost` / `http://127.0.0.1`).
 * - Disabled automatically in Incognito tabs or when turned off in Settings.
 * - Native GeckoView / OS Credential Manager / security keys remain one tap away via fallback.
 */
(function () {
  "use strict";

  if (window.top !== window.self) return;
  if (!window.location) return;
  var proto = window.location.protocol;
  var host = window.location.hostname || "";
  var isLoopback = host === "localhost" || host === "127.0.0.1";
  if (proto !== "https:" && !(proto === "http:" && isLoopback)) return;
  if (typeof window.wrappedJSObject === "undefined" || typeof exportFunction !== "function") {
    return;
  }

  var pageWin = window.wrappedJSObject;
  var ORIGIN = window.location.origin;

  function toBase64Url(buf) {
    if (!buf) return "";
    var bytes;
    if (buf instanceof ArrayBuffer) {
      bytes = new Uint8Array(buf);
    } else if (ArrayBuffer.isView(buf)) {
      bytes = new Uint8Array(buf.buffer, buf.byteOffset, buf.byteLength);
    } else if (typeof buf.byteLength === "number" && typeof buf.slice === "function") {
      bytes = new Uint8Array(buf.slice(0));
    } else {
      try {
        bytes = new Uint8Array(buf);
      } catch (_) {
        return "";
      }
    }
    var binary = "";
    for (var i = 0; i < bytes.length; i++) {
      binary += String.fromCharCode(bytes[i]);
    }
    return btoa(binary).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
  }

  function fromBase64UrlToPageArrayBuffer(b64url) {
    var norm = String(b64url || "")
      .trim()
      .replace(/-/g, "+")
      .replace(/_/g, "/");
    while (norm.length % 4 !== 0) {
      norm += "=";
    }
    var binary = atob(norm);
    var ab = new pageWin.ArrayBuffer(binary.length);
    var view = new pageWin.Uint8Array(ab);
    for (var i = 0; i < binary.length; i++) {
      view[i] = binary.charCodeAt(i);
    }
    return ab;
  }

  function makePageError(name, message) {
    try {
      return new pageWin.DOMException(String(message || name), String(name || "NotAllowedError"));
    } catch (_) {
      var err = new pageWin.Error(String(message || name));
      err.name = String(name || "NotAllowedError");
      return err;
    }
  }

  function serializeCreationOptions(pk) {
    var rp = pk.rp || {};
    var user = pk.user || {};
    var params = [];
    if (pk.pubKeyCredParams && pk.pubKeyCredParams.length) {
      for (var i = 0; i < pk.pubKeyCredParams.length; i++) {
        var p = pk.pubKeyCredParams[i];
        if (p) {
          params.push({ type: String(p.type || "public-key"), alg: Number(p.alg) });
        }
      }
    }
    var excludes = [];
    if (pk.excludeCredentials && pk.excludeCredentials.length) {
      for (var j = 0; j < pk.excludeCredentials.length; j++) {
        var ex = pk.excludeCredentials[j];
        if (ex && ex.id) {
          excludes.push({
            type: String(ex.type || "public-key"),
            id: toBase64Url(ex.id)
          });
        }
      }
    }
    var authSel = null;
    if (pk.authenticatorSelection) {
      authSel = {
        authenticatorAttachment: pk.authenticatorSelection.authenticatorAttachment
          ? String(pk.authenticatorSelection.authenticatorAttachment)
          : undefined,
        residentKey: pk.authenticatorSelection.residentKey
          ? String(pk.authenticatorSelection.residentKey)
          : undefined,
        requireResidentKey: Boolean(pk.authenticatorSelection.requireResidentKey),
        userVerification: pk.authenticatorSelection.userVerification
          ? String(pk.authenticatorSelection.userVerification)
          : "preferred"
      };
    }
    return {
      rp: {
        id: rp.id ? String(rp.id) : host,
        name: rp.name ? String(rp.name) : host
      },
      user: {
        id: toBase64Url(user.id),
        name: String(user.name || ""),
        displayName: String(user.displayName || user.name || "")
      },
      challenge: toBase64Url(pk.challenge),
      pubKeyCredParams: params,
      excludeCredentials: excludes,
      authenticatorSelection: authSel,
      attestation: pk.attestation ? String(pk.attestation) : "none"
    };
  }

  function serializeAssertionOptions(pk, mediation) {
    var allows = [];
    if (pk.allowCredentials && pk.allowCredentials.length) {
      for (var i = 0; i < pk.allowCredentials.length; i++) {
        var ac = pk.allowCredentials[i];
        if (ac && ac.id) {
          allows.push({
            type: String(ac.type || "public-key"),
            id: toBase64Url(ac.id)
          });
        }
      }
    }
    return {
      rpId: pk.rpId ? String(pk.rpId) : host,
      challenge: toBase64Url(pk.challenge),
      allowCredentials: allows,
      userVerification: pk.userVerification ? String(pk.userVerification) : "preferred",
      mediation: mediation ? String(mediation) : ""
    };
  }

  function buildPageRegistrationCredential(credJson) {
    var respJson = credJson.response || {};
    var id = String(credJson.id || "");
    var rawIdBuf = fromBase64UrlToPageArrayBuffer(credJson.rawId || id);
    var clientDataBuf = fromBase64UrlToPageArrayBuffer(respJson.clientDataJSON || "");
    var attestationBuf = fromBase64UrlToPageArrayBuffer(respJson.attestationObject || "");
    var authDataBuf = respJson.authenticatorData
      ? fromBase64UrlToPageArrayBuffer(respJson.authenticatorData)
      : null;
    var pubKeyBuf = respJson.publicKey
      ? fromBase64UrlToPageArrayBuffer(respJson.publicKey)
      : null;
    var alg = typeof respJson.publicKeyAlgorithm === "number" ? respJson.publicKeyAlgorithm : -7;
    var transportsArr = cloneInto(
      Array.isArray(respJson.transports) ? respJson.transports : ["internal"],
      pageWin
    );

    var responseObj = cloneInto({}, pageWin);
    responseObj.clientDataJSON = clientDataBuf;
    responseObj.attestationObject = attestationBuf;
    responseObj.getTransports = exportFunction(function () {
      return transportsArr;
    }, pageWin);
    responseObj.getAuthenticatorData = exportFunction(function () {
      return authDataBuf;
    }, pageWin);
    responseObj.getPublicKey = exportFunction(function () {
      return pubKeyBuf;
    }, pageWin);
    responseObj.getPublicKeyAlgorithm = exportFunction(function () {
      return alg;
    }, pageWin);

    var credential = cloneInto({}, pageWin);
    credential.id = id;
    credential.rawId = rawIdBuf;
    credential.type = "public-key";
    credential.authenticatorAttachment = String(credJson.authenticatorAttachment || "platform");
    credential.response = responseObj;
    credential.getClientExtensionResults = exportFunction(function () {
      return cloneInto({}, pageWin);
    }, pageWin);
    credential.toJSON = exportFunction(function () {
      return cloneInto(credJson, pageWin);
    }, pageWin);
    return credential;
  }

  function buildPageAssertionCredential(credJson) {
    var respJson = credJson.response || {};
    var id = String(credJson.id || "");
    var rawIdBuf = fromBase64UrlToPageArrayBuffer(credJson.rawId || id);
    var clientDataBuf = fromBase64UrlToPageArrayBuffer(respJson.clientDataJSON || "");
    var authDataBuf = fromBase64UrlToPageArrayBuffer(respJson.authenticatorData || "");
    var sigBuf = fromBase64UrlToPageArrayBuffer(respJson.signature || "");
    var userHandleBuf = respJson.userHandle
      ? fromBase64UrlToPageArrayBuffer(respJson.userHandle)
      : null;

    var responseObj = cloneInto({}, pageWin);
    responseObj.clientDataJSON = clientDataBuf;
    responseObj.authenticatorData = authDataBuf;
    responseObj.signature = sigBuf;
    responseObj.userHandle = userHandleBuf;

    var credential = cloneInto({}, pageWin);
    credential.id = id;
    credential.rawId = rawIdBuf;
    credential.type = "public-key";
    credential.authenticatorAttachment = String(credJson.authenticatorAttachment || "platform");
    credential.response = responseObj;
    credential.getClientExtensionResults = exportFunction(function () {
      return cloneInto({}, pageWin);
    }, pageWin);
    credential.toJSON = exportFunction(function () {
      return cloneInto(credJson, pageWin);
    }, pageWin);
    return credential;
  }

  function patchWebAuthn() {
    var nav = pageWin.navigator;
    if (!nav || !nav.credentials) return;
    var creds = nav.credentials;
    if (creds.__bansifyPasskeyPatched) return;
    try {
      creds.__bansifyPasskeyPatched = true;
    } catch (_) {}

    var origCreate = creds.create ? creds.create.bind(creds) : null;
    var origGet = creds.get ? creds.get.bind(creds) : null;

    function getBridgeState() {
      return browser.runtime
        .sendMessage({ type: "bansify_passkey_get_state", origin: ORIGIN })
        .catch(function () {
          return { enabled: false, deviceSecure: false };
        });
    }

    // Patch PublicKeyCredential capability probes so GitHub & WebAuthn sites see full passkey support.
    if (pageWin.PublicKeyCredential) {
      var pkc = pageWin.PublicKeyCredential;
      var origUvpaa =
        typeof pkc.isUserVerifyingPlatformAuthenticatorAvailable === "function"
          ? pkc.isUserVerifyingPlatformAuthenticatorAvailable.bind(pkc)
          : null;
      var origCond =
        typeof pkc.isConditionalMediationAvailable === "function"
          ? pkc.isConditionalMediationAvailable.bind(pkc)
          : null;
      var origCaps =
        typeof pkc.getClientCapabilities === "function"
          ? pkc.getClientCapabilities.bind(pkc)
          : null;

      try {
        pkc.isUserVerifyingPlatformAuthenticatorAvailable = exportFunction(function () {
          return new pageWin.Promise(function (resolve) {
            getBridgeState().then(function (st) {
              if (st && st.enabled && st.deviceSecure) {
                resolve(true);
              } else if (origUvpaa) {
                origUvpaa().then(resolve, function () {
                  resolve(false);
                });
              } else {
                resolve(false);
              }
            });
          });
        }, pageWin);
      } catch (_) {}

      try {
        pkc.isConditionalMediationAvailable = exportFunction(function () {
          return new pageWin.Promise(function (resolve) {
            getBridgeState().then(function (st) {
              if (st && st.enabled) {
                resolve(true);
              } else if (origCond) {
                origCond().then(resolve, function () {
                  resolve(false);
                });
              } else {
                resolve(false);
              }
            });
          });
        }, pageWin);
      } catch (_) {}

      try {
        pkc.getClientCapabilities = exportFunction(function () {
          return new pageWin.Promise(function (resolve) {
            getBridgeState().then(function (st) {
              var ready = Boolean(st && st.enabled && st.deviceSecure);
              if (ready) {
                resolve(
                  cloneInto(
                    {
                      conditionalCreate: false,
                      conditionalGet: true,
                      hybridTransport: false,
                      passkeyPlatformAuthenticator: true,
                      userVerifyingPlatformAuthenticator: true,
                      relatedOrigins: false
                    },
                    pageWin
                  )
                );
              } else if (origCaps) {
                origCaps().then(resolve, function () {
                  resolve(cloneInto({}, pageWin));
                });
              } else {
                resolve(cloneInto({}, pageWin));
              }
            });
          });
        }, pageWin);
      } catch (_) {}
    }

    if (origCreate) {
      creds.create = exportFunction(function (options) {
        if (!options || !options.publicKey) {
          return origCreate(options);
        }
        var serialized;
        try {
          serialized = serializeCreationOptions(options.publicKey);
        } catch (err) {
          return origCreate(options);
        }
        return new pageWin.Promise(function (resolve, reject) {
          browser.runtime
            .sendMessage({
              type: "bansify_passkey_create",
              origin: ORIGIN,
              tabUrl: String(window.location.href || ""),
              requestJson: JSON.stringify(serialized)
            })
            .then(
              function (res) {
                if (!res || res.status === "fallback") {
                  origCreate(options).then(resolve, reject);
                  return;
                }
                if (res.status === "ok" && res.credential) {
                  try {
                    resolve(buildPageRegistrationCredential(res.credential));
                  } catch (buildErr) {
                    reject(makePageError("UnknownError", "Could not build passkey response."));
                  }
                  return;
                }
                reject(
                  makePageError(
                    res.errorName || "NotAllowedError",
                    res.errorMessage || "Passkey creation was cancelled."
                  )
                );
              },
              function () {
                origCreate(options).then(resolve, reject);
              }
            );
        });
      }, pageWin);
    }

    if (origGet) {
      creds.get = exportFunction(function (options) {
        if (!options || !options.publicKey) {
          return origGet(options);
        }
        var mediation = options.mediation ? String(options.mediation) : "";
        // Never pop an unprompted sheet during conditional autofill polling.
        if (mediation === "conditional") {
          return origGet(options);
        }
        var serialized;
        try {
          serialized = serializeAssertionOptions(options.publicKey, mediation);
        } catch (err) {
          return origGet(options);
        }
        return new pageWin.Promise(function (resolve, reject) {
          browser.runtime
            .sendMessage({
              type: "bansify_passkey_get",
              origin: ORIGIN,
              tabUrl: String(window.location.href || ""),
              requestJson: JSON.stringify(serialized)
            })
            .then(
              function (res) {
                if (!res || res.status === "fallback") {
                  origGet(options).then(resolve, reject);
                  return;
                }
                if (res.status === "ok" && res.credential) {
                  try {
                    resolve(buildPageAssertionCredential(res.credential));
                  } catch (buildErr) {
                    reject(makePageError("UnknownError", "Could not build passkey assertion."));
                  }
                  return;
                }
                reject(
                  makePageError(
                    res.errorName || "NotAllowedError",
                    res.errorMessage || "Passkey sign-in was cancelled."
                  )
                );
              },
              function () {
                origGet(options).then(resolve, reject);
              }
            );
        });
      }, pageWin);
    }
  }

  try {
    patchWebAuthn();
  } catch (_) {}
})();
