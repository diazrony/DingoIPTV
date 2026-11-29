// Cifra el secreto del proveedor antes de guardarlo (AES-GCM de 256 bits).
// La clave se crea en la TV como NO exportable y vive en IndexedDB: el texto guardado en
// localStorage no sirve fuera de esta app. Si la TV no trae WebCrypto, la app NO guarda el secreto
// y lo pide de nuevo al abrir (nunca lo deja en claro).
(function (root) {
    'use strict';

    var DB_NAME = 'dingo-vault';
    var KEY_ID = 'main';
    var keyPromise = null;

    function subtle() {
        var c = root.crypto;
        return c && (c.subtle || c.webkitSubtle) ? { api: c.subtle || c.webkitSubtle, random: c } : null;
    }

    function openDb() {
        return new Promise(function (resolve, reject) {
            var req = indexedDB.open(DB_NAME, 1);
            req.onupgradeneeded = function () { req.result.createObjectStore('keys'); };
            req.onsuccess = function () { resolve(req.result); };
            req.onerror = function () { reject(req.error); };
        });
    }

    function readKey(db) {
        return new Promise(function (resolve, reject) {
            var r = db.transaction('keys').objectStore('keys').get(KEY_ID);
            r.onsuccess = function () { resolve(r.result || null); };
            r.onerror = function () { reject(r.error); };
        });
    }

    function writeKey(db, key) {
        return new Promise(function (resolve, reject) {
            var t = db.transaction('keys', 'readwrite');
            t.objectStore('keys').put(key, KEY_ID);
            t.oncomplete = function () { resolve(key); };
            t.onerror = t.onabort = function () { reject(t.error); };
        });
    }

    function getKey() {
        if (keyPromise) return keyPromise;
        var s = subtle();
        if (!s) return Promise.reject(new Error('Sin WebCrypto'));
        keyPromise = openDb().then(function (db) {
            return readKey(db).then(function (existing) {
                if (existing) return existing;
                return s.api.generateKey({ name: 'AES-GCM', length: 256 }, false, ['encrypt', 'decrypt']).then(function (k) {
                    return writeKey(db, k);
                });
            });
        });
        keyPromise.catch(function () { keyPromise = null; });
        return keyPromise;
    }

    function toB64(buf) {
        var bytes = new Uint8Array(buf), s = '';
        for (var i = 0; i < bytes.length; i++) s += String.fromCharCode(bytes[i]);
        return btoa(s);
    }

    function fromB64(text) {
        var s = atob(text), out = new Uint8Array(s.length);
        for (var i = 0; i < s.length; i++) out[i] = s.charCodeAt(i);
        return out;
    }

    function utf8(text) {
        var s = unescape(encodeURIComponent(text)), out = new Uint8Array(s.length);
        for (var i = 0; i < s.length; i++) out[i] = s.charCodeAt(i);
        return out;
    }

    function fromUtf8(bytes) {
        var s = '';
        for (var i = 0; i < bytes.length; i++) s += String.fromCharCode(bytes[i]);
        return decodeURIComponent(escape(s));
    }

    root.Dingo = root.Dingo || {};
    root.Dingo.vault = {
        available: function () { return !!subtle(); },

        /** Devuelve {iv, data} en base64, o rechaza si no se puede cifrar. */
        seal: function (text) {
            var s = subtle();
            return getKey().then(function (key) {
                var iv = new Uint8Array(12);
                s.random.getRandomValues(iv);
                return s.api.encrypt({ name: 'AES-GCM', iv: iv }, key, utf8(text)).then(function (data) {
                    return { iv: toB64(iv), data: toB64(data) };
                });
            });
        },

        unseal: function (sealed) {
            var s = subtle();
            return getKey().then(function (key) {
                return s.api.decrypt({ name: 'AES-GCM', iv: fromB64(sealed.iv) }, key, fromB64(sealed.data));
            }).then(function (plain) { return fromUtf8(new Uint8Array(plain)); });
        }
    };
})(window);
