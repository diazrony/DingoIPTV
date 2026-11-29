// Datos del usuario en el dispositivo: Perfiles, Proveedor, Favoritos, Para ver y progreso.
// Todo vive en localStorage de la app; no hay servidor propio.
(function (root) {
    'use strict';
    var util = typeof require === 'function' && typeof module !== 'undefined' ? require('./util.js') : root.Dingo.util;
    var xtream = typeof require === 'function' && typeof module !== 'undefined' ? require('./xtream.js') : root.Dingo.xtream;

    var KEY = 'dingo.v1';
    var MAX_NAME = 30;
    var RECENT_LIMIT = 20;
    var MAX_PROGRESS = 400;

    function memoryStorage() {
        var data = {};
        return {
            getItem: function (k) { return Object.prototype.hasOwnProperty.call(data, k) ? data[k] : null; },
            setItem: function (k, v) { data[k] = String(v); }
        };
    }

    function contentKey(c) { return c.kind + ':' + c.id; }

    function create(storage, clock) {
        storage = storage || (typeof localStorage !== 'undefined' ? localStorage : memoryStorage());
        clock = clock || function () { return Date.now(); };
        var listeners = [];
        var state = load();
        var runtimeProvider = null;
        // Datos de versiones anteriores que guardaban la contraseña en claro: se descartan.
        if (state.provider && state.provider.password) state.provider = null;

        function blank() { return { profiles: [], active: null, provider: null, saved: {}, progress: {} }; }

        function load() {
            try {
                var parsed = JSON.parse(storage.getItem(KEY) || 'null');
                if (parsed && typeof parsed === 'object') {
                    var b = blank();
                    for (var k in b) if (parsed[k] == null) parsed[k] = b[k];
                    return parsed;
                }
            } catch (e) { /* datos dañados: se empieza de cero */ }
            return blank();
        }

        function persist() {
            try { storage.setItem(KEY, JSON.stringify(state)); } catch (e) { /* sin espacio: se sigue en memoria */ }
            listeners.slice().forEach(function (fn) { fn(); });
        }

        function newId() { return 'p' + clock().toString(36) + Math.floor(Math.random() * 1e6).toString(36); }

        function scope() {
            if (!state.active || !state.provider) return null;
            return state.active + '|' + xtream.accountId(state.provider);
        }

        function shelf(name) {
            var s = scope();
            if (!s) return [];
            var entry = state.saved[s] = state.saved[s] || { favorites: [], planned: [] };
            return entry[name] = entry[name] || [];
        }

        var store = {
            onChange: function (fn) { listeners.push(fn); },

            // ---- Perfiles ----
            profiles: function () { return state.profiles.slice(); },
            activeProfile: function () { return state.active; },
            activeProfileName: function () {
                var p = state.profiles.filter(function (x) { return x.id === state.active; })[0];
                return p ? p.name : '';
            },
            ensureProfile: function () {
                if (!state.profiles.length) {
                    var id = newId();
                    state.profiles.push({ id: id, name: 'Principal' });
                    state.active = id;
                } else if (!state.profiles.some(function (p) { return p.id === state.active; })) {
                    state.active = state.profiles[0].id;
                }
                persist();
                return state.active;
            },
            addProfile: function (name) {
                var id = newId();
                state.profiles.push({ id: id, name: util.cleanProfileName(name) || 'Perfil' });
                state.active = id;
                persist();
                return id;
            },
            renameProfile: function (id, name) {
                state.profiles.forEach(function (p) { if (p.id === id) p.name = util.cleanProfileName(name) || p.name; });
                persist();
            },
            /** Quita un Perfil con sus datos. Siempre queda al menos uno. */
            removeProfile: function (id) {
                if (state.profiles.length <= 1) return;
                state.profiles = state.profiles.filter(function (p) { return p.id !== id; });
                [state.saved, state.progress].forEach(function (bucket) {
                    Object.keys(bucket).forEach(function (k) { if (k.indexOf(id + '|') === 0) delete bucket[k]; });
                });
                if (state.active === id) state.active = state.profiles[0].id;
                persist();
            },
            select: function (id) { state.active = id; persist(); },

            // ---- Proveedor ----
            // En disco solo van servidor, usuario y el secreto cifrado; el secreto en claro vive en memoria.
            provider: function () { return runtimeProvider; },
            /** Hay un proveedor guardado (aunque aún falte descifrar su secreto). */
            hasSavedProvider: function () { return !!state.provider; },
            savedProviderHint: function () { return state.provider ? { server: state.provider.server, user: state.provider.user } : null; },
            /** `seal(texto)` devuelve una promesa con el secreto cifrado; si falla, el secreto no se guarda. */
            saveProvider: function (account, seal) {
                return Promise.resolve().then(function () {
                    return seal ? seal(account.password) : Promise.reject(new Error('Sin cifrado'));
                }).then(function (sealed) { return sealed; }, function () { return null; }).then(function (sealed) {
                    state.provider = { server: account.server, user: account.user };
                    if (sealed) state.provider.sealed = sealed;
                    runtimeProvider = account;
                    persist();
                    return !!sealed;
                });
            },
            /** Descifra el secreto guardado. Devuelve la cuenta, o null si no hay o no se pudo. */
            unlockProvider: function (unseal) {
                var saved = state.provider;
                if (!saved || !saved.sealed || !unseal) return Promise.resolve(null);
                return unseal(saved.sealed).then(function (password) {
                    runtimeProvider = { server: saved.server, user: saved.user, password: password };
                    return runtimeProvider;
                }, function () { return null; });
            },
            clearProvider: function () { state.provider = null; runtimeProvider = null; persist(); },

            // ---- Estantes ----
            saved: function (name) { return shelf(name).slice(); },
            isSaved: function (name, content) {
                var k = contentKey(content);
                return shelf(name).some(function (s) { return contentKey(s.content) === k; });
            },
            /** Agrega o quita según estuviera; devuelve si quedó guardado. */
            toggleSaved: function (name, content) {
                var list = shelf(name);
                var k = contentKey(content);
                var at = -1;
                list.forEach(function (s, i) { if (contentKey(s.content) === k) at = i; });
                if (at >= 0) { list.splice(at, 1); persist(); return false; }
                list.unshift({ content: content, savedAt: clock() });
                persist();
                return true;
            },

            // ---- Progreso y Últimos vistos ----
            progressOf: function (content) {
                var s = scope();
                var all = s && state.progress[s];
                return all ? all[contentKey(content)] || null : null;
            },
            /**
             * Guarda dónde va la persona. Los canales en vivo no tienen posición, pero sí cuentan como visto.
             * Al terminar, la posición vuelve a cero para poder verlo de nuevo desde el inicio.
             */
            saveProgress: function (content, positionMs, finished) {
                var s = scope();
                if (!s) return;
                var all = state.progress[s] = state.progress[s] || {};
                all[contentKey(content)] = {
                    content: content,
                    positionMs: finished || content.kind === 'live' ? 0 : Math.max(0, Math.floor(positionMs)),
                    finished: !!finished, updatedAt: clock()
                };
                var keys = Object.keys(all);
                if (keys.length > MAX_PROGRESS) {
                    keys.sort(function (a, b) { return all[a].updatedAt - all[b].updatedAt; })
                        .slice(0, keys.length - MAX_PROGRESS).forEach(function (k) { delete all[k]; });
                }
                persist();
            },
            recent: function (limit) {
                var s = scope();
                var all = (s && state.progress[s]) || {};
                var rows = Object.keys(all).map(function (k) { return all[k]; })
                    .sort(function (a, b) { return b.updatedAt - a.updatedAt; });
                return util.latestPerSeries(rows).slice(0, limit || RECENT_LIMIT);
            },
            /** Avance de cada episodio visto de una Serie, por id de episodio. */
            episodeProgress: function (seriesId) {
                var s = scope();
                var all = (s && state.progress[s]) || {};
                var out = {};
                Object.keys(all).forEach(function (k) {
                    var p = all[k];
                    if (p.content.kind === 'episode' && p.content.seriesId === seriesId) out[p.content.id] = p;
                });
                return out;
            }
        };
        return store;
    }

    var api = { create: create, memoryStorage: memoryStorage, contentKey: contentKey };
    if (typeof module !== 'undefined' && module.exports) module.exports = api;
    else { root.Dingo = root.Dingo || {}; root.Dingo.store = api; }
})(typeof window !== 'undefined' ? window : this);
