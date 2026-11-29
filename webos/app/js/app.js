// Arranque y navegación entre pantallas.
(function (root) {
    'use strict';
    var D = root.Dingo;
    var h = D.ui.h;

    D.VERSION = '1.1.1';

    var TABS = [
        ['home', 'Inicio'], ['live', 'TV en vivo'], ['movie', 'Películas'],
        ['series', 'Series'], ['search', 'Buscar'], ['settings', 'Ajustes']
    ];

    var host = document.getElementById('app');
    var stack = [];        // [{ name, params, focusIndex }]
    var current = null;    // pantalla montada
    var pendingFocus = null;

    var store = D.store.create();

    function focusables() {
        var all = host.querySelectorAll('.f'), out = [];
        for (var i = 0; i < all.length; i++) if (all[i].offsetWidth > 0) out.push(all[i]);
        return out;
    }

    function topbar(activeTab) {
        var tabs = h('div', { class: 'tabs' }, TABS.map(function (t) {
            return D.ui.focusable(h('div', { class: 'tab' + (t[0] === activeTab ? ' current' : ''), text: t[1] }), function () { app.goTab(t[0]); });
        }));
        var chip = D.ui.focusable(h('div', { class: 'profile-chip', text: '👤 ' + (store.activeProfileName() || 'Perfil') }), function () {
            app.go('profiles', {});
        });
        return h('div', { class: 'topbar' }, h('div', { class: 'brand' }, h('img', { src: 'assets/logo.png', alt: '' }), 'Dingo IPTV'), tabs, chip);
    }

    function unmount() {
        if (current && current.destroy) { try { current.destroy(); } catch (e) { /* pantalla ya liberada */ } }
        current = null;
        host.innerHTML = '';
        D.nav.setHandler(null);
    }

    function mount(entry) {
        unmount();
        var make = D.screens[entry.name];
        pendingFocus = entry.focusIndex != null ? entry.focusIndex : null;
        var screen = make(entry.params || {});
        current = screen;
        var tab = screen.tab;
        if (tab) host.appendChild(topbar(tab));
        host.appendChild(screen.el);
        if (screen.onKey) D.nav.setHandler(screen.onKey);
        if (screen.ready) app.ready();
    }

    var app = {
        store: store,

        /** Cada pantalla avisa cuando ya pintó su contenido; entonces se pone el foco. */
        ready: function () {
            if (!current) return;
            var list = focusables();
            var target = null;
            if (pendingFocus != null && list[pendingFocus]) target = list[pendingFocus];
            if (!target && current.focusAfterReady) target = current.focusAfterReady();
            if (!target) target = host.querySelector('.screen .f') || list[0];
            pendingFocus = null;
            if (target) D.nav.focus(target);
        },

        go: function (name, params) {
            if (stack.length) {
                var list = focusables();
                stack[stack.length - 1].focusIndex = list.indexOf(document.activeElement);
                if (stack[stack.length - 1].focusIndex < 0) stack[stack.length - 1].focusIndex = null;
            }
            var entry = { name: name, params: params || {}, focusIndex: null };
            stack.push(entry);
            mount(entry);
        },

        replace: function (name, params) {
            stack.pop();
            var entry = { name: name, params: params || {}, focusIndex: null };
            stack.push(entry);
            mount(entry);
        },

        /** Cambia de sección principal: reinicia el historial. */
        goTab: function (tab) {
            stack = [];
            if (tab === 'live' || tab === 'movie' || tab === 'series') app.go('browse', { kind: tab });
            else app.go(tab, {});
        },

        back: function () {
            if (stack.length > 1) {
                stack.pop();
                mount(stack[stack.length - 1]);
                return;
            }
            var top = stack[0];
            if (top && (top.name === 'home' || top.name === 'connect' || top.name === 'profiles')) {
                // Atrás en la pantalla principal cierra la app.
                if (root.PalmSystem && root.PalmSystem.platformBack) root.PalmSystem.platformBack();
                else if (root.webOS && root.webOS.platformBack) root.webOS.platformBack();
                else root.close();
                return;
            }
            app.goTab('home');
        },

        /** Cierra la sesión: olvida al proveedor y su contraseña y vuelve al acceso. Perfiles y favoritos se conservan. */
        logout: function () {
            store.clearProvider();
            D.catalog.clear().catch(function () {}).then(function () {
                stack = [];
                app.go('connect', {});
            });
        },

        /** Descarga el catálogo en segundo plano; no bloquea la interfaz. */
        refreshCatalog: function (force) {
            var account = store.provider();
            var scope = D.scopeId();
            if (!account) return;
            D.catalog.isStale(scope).then(function (stale) {
                if (stale || force) D.catalog.sync(D.xtream.client(account), scope, force);
            }).catch(function () {});
        },

        /** Después de conectar o cambiar de perfil: carga el catálogo guardado y entra a Inicio. */
        afterConnect: function () {
            store.ensureProfile();
            var scope = D.scopeId();
            D.catalog.load(scope).catch(function () {}).then(function () {
                app.goTab('home');
                app.refreshCatalog(false);
            });
        }
    };

    D.app = app;

    // El puntero mágico del control LG mueve el foco al pasar sobre un elemento.
    document.addEventListener('mouseover', function (e) {
        var el = e.target;
        while (el && el !== document.body && !(el.classList && el.classList.contains('f'))) el = el.parentNode;
        if (el && el.classList && el.classList.contains('f') && document.activeElement !== el && el.tagName !== 'INPUT') el.focus();
    });

    function boot() {
        if (!store.hasSavedProvider()) {
            app.go('connect', {});
            return;
        }
        store.unlockProvider(D.vault.available() ? D.vault.unseal : null).then(function (account) {
            if (!account) {
                // No hay secreto guardado o la TV no pudo descifrarlo: se pide de nuevo.
                app.go('connect', { hint: store.savedProviderHint() });
                return;
            }
            store.ensureProfile();
            var scope = D.scopeId();
            return D.catalog.load(scope).catch(function () {}).then(function () {
                if (store.profiles().length > 1) app.go('profiles', {});
                else app.go('home', {});
                app.refreshCatalog(false);
            });
        });
    }

    if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', boot);
    else boot();
})(window);
