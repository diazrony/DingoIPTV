// Catálogo local en IndexedDB: se descarga categoría por categoría y se consulta al instante.
// Un registro por categoría (kind:categoryId → lista de contenidos), así la descarga es reanudable.
(function (root) {
    'use strict';
    var util = root.Dingo.util;

    var DB_NAME = 'dingo-catalog';
    var KINDS = ['live', 'movie', 'series'];
    var FRESH_MS = 12 * 3600 * 1000;
    var CONCURRENCY = 3;

    var db = null;
    var index = {};      // kind → [{c: Content, k: searchKey}]
    var cats = {};       // kind → [{id, name}]
    var status = { running: false, done: 0, total: 0, error: '' };
    var listeners = [];

    function notify() { listeners.slice().forEach(function (fn) { fn(status); }); }

    function open() {
        if (db) return Promise.resolve(db);
        return new Promise(function (resolve, reject) {
            var req = indexedDB.open(DB_NAME, 1);
            req.onupgradeneeded = function () {
                var d = req.result;
                d.createObjectStore('cats');   // `${scope}|kind` → categorías
                d.createObjectStore('items');  // `${scope}|kind:cat` → contenidos
                d.createObjectStore('meta');   // `${scope}` → { completedAt }
            };
            req.onsuccess = function () { db = req.result; resolve(db); };
            req.onerror = function () { reject(req.error); };
        });
    }

    function tx(store, mode, fn) {
        return open().then(function (d) {
            return new Promise(function (resolve, reject) {
                var t = d.transaction(store, mode);
                var result;
                t.oncomplete = function () { resolve(result); };
                t.onerror = t.onabort = function () { reject(t.error); };
                result = fn(t.objectStore(store));
            });
        });
    }

    function get(store, key) {
        return open().then(function (d) {
            return new Promise(function (resolve, reject) {
                var r = d.transaction(store).objectStore(store).get(key);
                r.onsuccess = function () { resolve(r.result); };
                r.onerror = function () { reject(r.error); };
            });
        });
    }

    function put(store, key, value) { return tx(store, 'readwrite', function (s) { s.put(value, key); }); }

    function compact(c) {
        // Solo lo necesario para listar y buscar; el detalle se pide al abrir cada contenido.
        return { kind: c.kind, id: c.id, title: c.title, extension: c.extension, cover: c.cover, episode: c.episode };
    }

    function pool(tasks, size) {
        var i = 0;
        function next() {
            if (i >= tasks.length) return Promise.resolve();
            return tasks[i++]().then(next);
        }
        var workers = [];
        for (var n = 0; n < size; n++) workers.push(next());
        return Promise.all(workers);
    }

    var catalog = {
        status: function () { return status; },
        onStatus: function (fn) { listeners.push(fn); },
        offStatus: function (fn) { listeners = listeners.filter(function (x) { return x !== fn; }); },

        /** Lee lo que ya está guardado para esta cuenta y arma el índice de búsqueda en memoria. */
        load: function (scope) {
            index = {}; cats = {};
            return Promise.all(KINDS.map(function (kind) {
                return get('cats', scope + '|' + kind).then(function (list) {
                    cats[kind] = list || [];
                    return Promise.all(cats[kind].map(function (cat) {
                        return get('items', scope + '|' + kind + ':' + cat.id);
                    }));
                }).then(function (lists) {
                    var rows = [];
                    lists.forEach(function (l) {
                        (l || []).forEach(function (c) { rows.push({ c: c, k: util.searchKey(c.title) }); });
                    });
                    index[kind] = rows;
                });
            }));
        },

        /** ¿Hace falta descargar? Sí si nunca terminó o pasaron más de 12 h. */
        isStale: function (scope) {
            return get('meta', scope).then(function (m) { return !m || !m.completedAt || Date.now() - m.completedAt > FRESH_MS; });
        },

        categories: function (kind) { return cats[kind] || []; },

        /** Contenido de una categoría (vacío = todo el tipo). */
        browse: function (kind, categoryId) {
            var rows = index[kind] || [];
            if (!categoryId) return rows.map(function (r) { return r.c; });
            return rows.filter(function (r) { return r.c.categoryId === categoryId; }).map(function (r) { return r.c; });
        },

        counts: function () {
            var n = {};
            KINDS.forEach(function (k) { n[k] = (index[k] || []).length; });
            return n;
        },

        /** Búsqueda sin acentos ni mayúsculas; primero los que empiezan por el término. */
        search: function (text, kind, limit) {
            var term = util.searchKey(text);
            if (!term) return [];
            var starts = [], contains = [], seen = {};
            (index[kind] || []).forEach(function (r) {
                var at = r.k.indexOf(term);
                if (at < 0 || seen[r.c.id]) return;
                seen[r.c.id] = true;
                (at === 0 ? starts : contains).push(r.c);
            });
            return starts.concat(contains).slice(0, limit || 60);
        },

        /** Descarga el catálogo completo. Muestra el avance real vía onStatus. */
        sync: function (client, scope, force) {
            if (status.running) return Promise.resolve();
            status = { running: true, done: 0, total: 0, error: '' };
            notify();
            var lists = {};
            return Promise.all(KINDS.map(function (kind) {
                return client.categories(kind).then(function (list) { lists[kind] = list; });
            })).then(function () {
                var tasks = [];
                KINDS.forEach(function (kind) {
                    status.total += lists[kind].length;
                    lists[kind].forEach(function (cat) {
                        tasks.push(function () {
                            return client.contents(kind, cat.id).then(function (items) {
                                items.forEach(function (c) { c.categoryId = cat.id; });
                                return put('items', scope + '|' + kind + ':' + cat.id, items.map(function (c) {
                                    var x = compact(c); x.categoryId = cat.id; return x;
                                }));
                            }).then(function () { status.done++; notify(); });
                        });
                    });
                });
                notify();
                return pool(tasks, CONCURRENCY);
            }).then(function () {
                return Promise.all(KINDS.map(function (kind) { return put('cats', scope + '|' + kind, lists[kind]); }));
            }).then(function () {
                return put('meta', scope, { completedAt: Date.now() });
            }).then(function () {
                return catalog.load(scope);
            }).then(function () {
                status = { running: false, done: status.total, total: status.total, error: '' };
                notify();
            }).catch(function (e) {
                status = { running: false, done: status.done, total: status.total, error: (e && e.message) || 'No se pudo descargar el catálogo.' };
                notify();
            });
        },

        clear: function (scope) {
            index = {}; cats = {};
            return open().then(function (d) {
                return new Promise(function (resolve) {
                    var names = ['cats', 'items', 'meta'];
                    var t = d.transaction(names, 'readwrite');
                    names.forEach(function (n) { t.objectStore(n).clear(); });
                    t.oncomplete = t.onerror = t.onabort = function () { resolve(); };
                });
            });
        }
    };

    root.Dingo = root.Dingo || {};
    root.Dingo.catalog = catalog;
})(window);
