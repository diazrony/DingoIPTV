// Pantallas: conectar, perfiles, inicio, catálogo por tipo, búsqueda, detalle, reproductor y ajustes.
// Cada pantalla es fn(params, app) → { el, tab?, bar?, onKey?, destroy? } y llama a app.ready() cuando ya pintó.
(function (root) {
    'use strict';
    var D = root.Dingo;
    var util = D.util, xtream = D.xtream, ui = D.ui, h = ui.h;
    var CHUNK = 40;

    function app() { return D.app; }
    function store() { return D.app.store; }

    function ensureClient() {
        var account = store().provider();
        return account ? xtream.client(account) : null;
    }

    function scopeId() {
        return store().activeProfile() + '|' + xtream.accountId(store().provider());
    }

    // ---------- Conectar el Proveedor ----------

    function connect(params) {
        var hint = (params && params.hint) || null;
        var server = ui.textInput({ value: hint ? hint.server : '', placeholder: 'tv.miproveedor.com:8443', inputmode: 'url' });
        var user = ui.textInput({ value: hint ? hint.user : '', placeholder: 'tu usuario' });
        var pass = ui.textInput({ type: 'password', placeholder: 'tu contraseña' });
        var msg = h('div', { class: 'msg muted' });
        var testing = false, attempted = false;
        var okHint = 'Pulsa OK para escribir con el teclado. Enter pasa al campo de abajo.';
        var fServer = ui.field('Servidor', server, { step: '1', focusHint: okHint, help: 'La dirección que te dio tu proveedor. Si no escribes https://, se agrega sola.' });
        var fUser = ui.field('Usuario', user, { step: '2', focusHint: okHint });
        var fPass = ui.field('Contraseña', pass, { step: '3', focusHint: 'Pulsa OK para escribir. Enter conecta.' });
        var toggle = ui.button('Mostrar contraseña', function () {
            pass.type = pass.type === 'password' ? 'text' : 'password';
            toggle.textContent = pass.type === 'password' ? 'Mostrar contraseña' : 'Ocultar contraseña';
        });
        var connectBtn;

        function validate() {
            var r = xtream.checkConnect(server.value, user.value, pass.value);
            fServer.setError(attempted ? r.server : null);
            fUser.setError(attempted ? r.user : null);
            fPass.setError(attempted ? r.password : null);
            return r;
        }

        function submit() {
            if (testing) return;
            attempted = true;
            var r = validate();
            if (r.any) {
                // Lleva el foco al primer campo con problema.
                D.nav.focus(r.server ? server : r.user ? user : pass);
                msg.className = 'msg error';
                msg.textContent = 'Revisa los campos marcados.';
                return;
            }
            var account = xtream.makeAccount(xtream.normalizeServer(server.value), user.value, pass.value);
            testing = true;
            connectBtn.textContent = 'Probando conexión…';
            msg.className = 'msg muted';
            msg.textContent = 'Verificando tu cuenta con el proveedor…';
            xtream.client(account).verify().then(function () {
                var seal = D.vault.available() ? D.vault.seal : null;
                return store().saveProvider(account, seal).then(function () {
                    store().ensureProfile();
                    return D.catalog.clear();
                }).then(function () { app().afterConnect(); });
            }).catch(function (e) {
                testing = false;
                connectBtn.textContent = 'Probar y continuar';
                msg.className = 'msg error';
                msg.textContent = e.message || xtream.GENERIC_FAILURE;
            });
        }

        [server, user, pass].forEach(function (input, i, all) {
            input.addEventListener('input', function () { if (attempted) validate(); });
            input.addEventListener('keydown', function (e) {
                if (e.keyCode !== 13) return;
                e.preventDefault();
                if (all[i + 1]) D.nav.focus(all[i + 1]); else submit();
            });
        });
        connectBtn = ui.button('Probar y continuar', submit, true);

        var el = h('div', { class: 'screen center' },
            h('div', { class: 'form' },
                h('img', { class: 'logo', src: 'assets/logo.png', alt: '' }),
                h('h1', { text: 'Conecta tu proveedor' }),
                h('p', { class: 'lead muted', text: 'Escribe los datos que te dio tu proveedor de IPTV. Se prueban antes de guardar nada.' }),
                fServer, fUser, fPass,
                h('div', { class: 'actions' }, toggle, connectBtn,
                    params && params.cancel ? ui.button('Cancelar', function () { app().back(); }) : null),
                msg,
                h('p', { class: 'legal', text: 'Dingo IPTV es solo un reproductor: no incluye canales ni listas. Tu contraseña se guarda cifrada y todo se queda en esta TV.' })));
        return { el: el, ready: true, focusAfterReady: function () { return server; } };
    }

    // ---------- Perfiles ----------

    var AVATAR_COLORS = ['#E8833A', '#E6BE7E', '#E39C86', '#C4621F', '#A14E14'];
    var MAX_PROFILES = 6;

    function avatar(name, big, ring) {
        var color = AVATAR_COLORS[util.profileColorIndex(name, AVATAR_COLORS.length)];
        return h('div', { class: 'avatar' + (big ? ' big' : '') + (ring ? ' ring' : ''), style: 'background:' + color, text: util.profileInitial(name) });
    }

    /**
     * «¿Quién va a ver?»: todos los perfiles a la vista. Desde aquí se elige perfil, se administran
     * (cambiar el nombre, quitar, agregar) y se cierra la sesión para volver a la pantalla de acceso.
     */
    function profilePicker(params) {
        var root = h('div', { class: 'screen center' });
        var manage = false;
        var form = null;      // null = sin formulario, '+' = nuevo, o el id del perfil a editar
        var confirm = (params && params.confirm) || null;   // 'delete' | 'logout'
        var attempted = false;

        function render(focusSelector) {
            root.innerHTML = '';
            if (form != null) renderForm();
            else if (confirm === 'logout') renderLogout();
            else renderList();
            var target = focusSelector ? root.querySelector(focusSelector) : null;
            D.nav.focus(target || root.querySelector('.f'));
        }

        function renderList() {
            var profiles = store().profiles();
            var active = store().activeProfile();
            var row = h('div', { class: 'profiles' });
            profiles.forEach(function (p) {
                var isActive = p.id === active;
                row.appendChild(ui.focusable(h('div', { class: 'profile' + (isActive ? ' active' : ''), 'data-id': p.id },
                    avatar(p.name, false, isActive),
                    h('div', { class: 'name', text: p.name }),
                    h('div', { class: 'sub' + (manage ? ' edit' : ''), text: manage ? 'Editar' : isActive ? 'Perfil actual' : '\u00a0' })), function () {
                    if (manage) { form = p.id; attempted = false; render(); return; }
                    store().select(p.id);
                    app().goTab('home');
                }));
            });
            if (profiles.length < MAX_PROFILES) {
                row.appendChild(ui.focusable(h('div', { class: 'profile', 'data-id': '+' },
                    h('div', { class: 'avatar plus', text: '+' }),
                    h('div', { class: 'name', text: 'Agregar perfil' }),
                    h('div', { class: 'sub', text: '\u00a0' })), function () { form = '+'; attempted = false; render(); }));
            }
            root.appendChild(h('h1', { text: manage ? 'Administrar perfiles' : '¿Quién va a ver?' }));
            if (manage) root.appendChild(h('p', { class: 'muted', text: 'Elige un perfil para cambiarle el nombre o quitarlo.' }));
            root.appendChild(row);
            root.appendChild(h('div', { class: 'actions' },
                ui.button(manage ? 'Listo' : 'Administrar perfiles', function () { manage = !manage; render(); }, manage),
                manage ? null : ui.button('Cerrar sesión', function () { confirm = 'logout'; render(); })));
            // El foco empieza en el perfil actual.
            var current = row.querySelector('.profile.active') || row.querySelector('.profile');
            if (current) setTimeout(function () { D.nav.focus(current); }, 0);
        }

        function renderForm() {
            var profiles = store().profiles();
            var editing = profiles.filter(function (p) { return p.id === form; })[0] || null;
            var others = profiles.filter(function (p) { return p.id !== form; }).map(function (p) { return p.name; });
            var input = ui.textInput({ placeholder: 'Por ejemplo, tu nombre', maxlength: String(util.MAX_PROFILE_NAME), value: editing ? editing.name : '' });
            var box = ui.field('Nombre del perfil', input, { focusHint: 'Pulsa OK para escribir. Enter guarda.' });
            var holder = h('div', { class: 'avatar-holder' });

            function paintAvatar() {
                holder.innerHTML = '';
                holder.appendChild(avatar(input.value || (editing ? editing.name : '?'), true, false));
            }
            function paintError() { box.setError(attempted ? util.checkProfileName(input.value, others) : null); }
            function save() {
                attempted = true;
                if (util.checkProfileName(input.value, others)) { paintError(); D.nav.focus(input); return; }
                if (editing) store().renameProfile(editing.id, util.cleanProfileName(input.value));
                else store().addProfile(util.cleanProfileName(input.value));
                form = null;
                render();
            }
            input.addEventListener('input', function () { paintAvatar(); paintError(); });
            input.addEventListener('keydown', function (e) { if (e.keyCode === 13) { e.preventDefault(); save(); } });
            paintAvatar();

            var body = h('div', { class: 'form', style: 'margin:0 auto' }, box);
            if (confirm === 'delete' && editing) {
                body.appendChild(h('p', { class: 'error', style: 'margin-top:12px', text: 'Se borran los favoritos y lo que ha visto «' + editing.name + '». No se puede deshacer.' }));
                body.appendChild(h('div', { class: 'actions' },
                    ui.button('Sí, quitar perfil', function () { store().removeProfile(editing.id); confirm = null; form = null; render(); }),
                    ui.button('No, conservarlo', function () { confirm = null; render(); }, true)));
            } else {
                body.appendChild(h('div', { class: 'actions' },
                    ui.button(editing ? 'Guardar' : 'Crear perfil', save, true),
                    ui.button('Cancelar', function () { form = null; render(); }),
                    editing && profiles.length > 1 ? ui.button('Quitar este perfil', function () { confirm = 'delete'; render(); }) : null));
            }
            root.appendChild(h('h1', { text: editing ? 'Editar perfil' : 'Nuevo perfil' }));
            root.appendChild(holder);
            root.appendChild(body);
            if (!(confirm === 'delete' && editing)) setTimeout(function () { D.nav.focus(input); }, 0);
        }

        function renderLogout() {
            root.appendChild(h('h1', { text: '¿Cerrar sesión?' }));
            root.appendChild(h('p', { class: 'muted', style: 'max-width:760px;margin:12px auto 24px', text: 'Se borran de esta TV los datos de acceso de tu proveedor y volverás a la pantalla de acceso. Tus perfiles y favoritos se conservan.' }));
            root.appendChild(h('div', { class: 'actions' },
                ui.button('Sí, cerrar sesión', function () { app().logout(); }, true),
                ui.button('Cancelar', function () { confirm = null; render(); })));
        }

        // Atrás sube un nivel: confirmación → formulario → administrar → pantalla anterior.
        function onKey(action) {
            if (action !== 'back') return false;
            if (confirm != null) { confirm = null; render(); return true; }
            if (form != null) { form = null; render(); return true; }
            if (manage) { manage = false; render(); return true; }
            return false;
        }

        render();
        return { el: root, ready: true, onKey: onKey };
    }

    // ---------- Inicio ----------

    function shelf(title, emptyText, items, build) {
        var body = items.length
            ? h('div', { class: 'row' }, items.map(build))
            : h('div', { class: 'empty', text: emptyText });
        return h('div', { class: 'shelf' }, h('h3', { text: title }), body);
    }

    function syncBanner() {
        var box = h('div', { class: 'sync hidden' });
        function paint(s) {
            if (s.running) {
                box.classList.remove('hidden');
                var pct = s.total ? Math.round(100 * s.done / s.total) : 0;
                box.innerHTML = '';
                box.appendChild(h('div', { text: s.total ? 'Descargando el catálogo… ' + s.done + ' de ' + s.total + ' categorías' : 'Preparando la descarga del catálogo…' }));
                box.appendChild(h('div', { class: 'bar' }, h('i', { style: 'width:' + pct + '%' })));
            } else if (s.error) {
                box.classList.remove('hidden');
                box.textContent = s.error + ' Se puede reintentar desde Ajustes.';
            } else {
                box.classList.add('hidden');
            }
        }
        paint(D.catalog.status());
        D.catalog.onStatus(paint);
        return { el: box, destroy: function () { D.catalog.offStatus(paint); } };
    }

    function home() {
        var banner = syncBanner();
        var page = h('div', { class: 'page scroll-y' }, banner.el);

        function openRecent(entry) {
            var c = entry.content;
            if (c.kind === 'episode') {
                // Seguir con el mismo episodio, o con el siguiente si ya se vio entero.
                var series = { kind: 'series', id: c.seriesId, title: c.seriesTitle, cover: c.cover, extension: '', plot: '' };
                app().go('detail', { content: series });
            } else {
                app().go('detail', { content: c });
            }
        }

        function draw() {
            while (page.children.length > 1) page.removeChild(page.lastChild);
            var recent = store().recent();
            page.appendChild(shelf('Últimos vistos', 'Aquí aparecerá lo que veas.', recent, function (entry) {
                var c = entry.content;
                return ui.card({
                    title: c.kind === 'episode' ? c.seriesTitle : c.title, subtitle: util.recentSubtitle(entry),
                    cover: c.cover, live: c.kind === 'live', onClick: function () { openRecent(entry); }
                });
            }));
            ['planned', 'favorites'].forEach(function (name) {
                var title = name === 'planned' ? 'Para ver' : 'Favoritos';
                var empty = name === 'planned' ? 'Guarda títulos para verlos después desde su detalle.' : 'Agrega canales, películas o series a Favoritos desde su detalle.';
                page.appendChild(shelf(title, empty, store().saved(name), function (s) {
                    return ui.contentCard(s.content, function () { app().go('detail', { content: s.content }); });
                }));
            });
        }
        draw();
        return { el: h('div', { class: 'screen with-bar' }, page), tab: 'home', ready: true, destroy: banner.destroy };
    }

    // ---------- Catálogo por tipo (TV en vivo, Películas, Series) ----------

    var browseCache = {}; // lo traído directo del proveedor mientras el catálogo local aún no existe

    function browse(params) {
        var kind = params.kind;
        var client = ensureClient();
        var title = { live: 'TV en vivo', movie: 'Películas', series: 'Series' }[kind];
        var catsEl = h('div', { class: 'cats scroll-y' });
        var gridEl = h('div', { class: 'grid' });
        var banner = syncBanner();
        var wrap = h('div', { class: 'grid-wrap scroll-y' }, banner.el, gridEl);
        var current = params.categoryId || '';
        var items = [], shown = 0, token = 0, ctx;

        function categories() {
            var local = D.catalog.categories(kind);
            if (local.length) return Promise.resolve(local);
            if (browseCache[kind + ':cats']) return Promise.resolve(browseCache[kind + ':cats']);
            return client.categories(kind).then(function (list) { browseCache[kind + ':cats'] = list; return list; });
        }

        function itemsOf(categoryId) {
            if (D.catalog.categories(kind).length) return Promise.resolve(D.catalog.browse(kind, categoryId));
            var key = kind + ':' + categoryId;
            if (browseCache[key]) return Promise.resolve(browseCache[key]);
            return client.contents(kind, categoryId).then(function (list) { browseCache[key] = list; return list; });
        }

        function more() {
            var old = gridEl.querySelector('.more');
            var firstNew = null;
            if (old) old.parentNode.removeChild(old);
            items.slice(shown, shown + CHUNK).forEach(function (c) {
                var node = ui.contentCard(c, function () { app().go('detail', { content: c }); });
                if (!firstNew) firstNew = node;
                gridEl.appendChild(node);
            });
            shown = Math.min(items.length, shown + CHUNK);
            if (shown < items.length) {
                gridEl.appendChild(ui.focusable(h('div', { class: 'card more' },
                    h('div', { class: 'name', text: 'Mostrar más (' + (items.length - shown) + ')' })), more));
            }
            if (old && firstNew) D.nav.focus(firstNew);
        }

        function showCategory(id) {
            current = id;
            var mine = ++token;
            gridEl.innerHTML = '';
            gridEl.appendChild(h('div', { class: 'empty', text: 'Cargando…' }));
            itemsOf(id).then(function (list) {
                if (mine !== token) return;
                items = list; shown = 0;
                gridEl.innerHTML = '';
                if (!items.length) gridEl.appendChild(h('div', { class: 'empty', text: 'No hay contenido en esta categoría.' }));
                more();
                [].forEach.call(catsEl.querySelectorAll('.cat'), function (n) {
                    n.classList.toggle('current', n.getAttribute('data-id') === id);
                });
            }).catch(function (e) {
                if (mine !== token) return;
                gridEl.innerHTML = '';
                gridEl.appendChild(h('div', { class: 'empty error', text: e.message || xtream.GENERIC_FAILURE }));
            });
        }

        function drawCats(list) {
            catsEl.innerHTML = '';
            var all = [{ id: '', name: 'Todo' }].concat(list);
            all.forEach(function (c) {
                var node = ui.focusable(h('div', { class: 'cat' + (c.id === current ? ' current' : ''), 'data-id': c.id, text: c.name }), function () {
                    showCategory(c.id);
                    var firstCard = gridEl.querySelector('.f');
                    if (firstCard) D.nav.focus(firstCard);
                });
                // Al recorrer las categorías se ve su contenido sin pulsar OK.
                node.addEventListener('focus', function () { if (current !== c.id) showCategory(c.id); });
                catsEl.appendChild(node);
            });
        }

        // Mientras el catálogo local se descarga, cuando termine se repinta con lo guardado.
        function onStatus(s) { if (!s.running && !s.error && D.catalog.categories(kind).length && !browseCache.reloaded) { browseCache.reloaded = true; categories().then(drawCats); } }
        D.catalog.onStatus(onStatus);
        browseCache.reloaded = false;

        categories().then(function (list) {
            drawCats(list);
            showCategory(current);
            app().ready();
        }).catch(function (e) {
            gridEl.innerHTML = '';
            gridEl.appendChild(h('div', { class: 'empty error', text: e.message || xtream.GENERIC_FAILURE }));
            app().ready();
        });

        return {
            el: h('div', { class: 'screen with-bar' },
                h('h2', { text: title, style: 'padding:0 64px;height:48px' }),
                h('div', { class: 'browse', style: 'position:absolute;top:56px;left:0;right:0;bottom:0;height:auto' }, catsEl, wrap)),
            tab: kind,
            destroy: function () { banner.destroy(); D.catalog.offStatus(onStatus); },
            focusAfterReady: function () { return catsEl.querySelector('.cat.current') || catsEl.querySelector('.f'); }
        };
    }

    // ---------- Búsqueda ----------

    function search(params) {
        var input = ui.textInput({ placeholder: 'Buscar canales, películas y series', value: (params && params.query) || '' });
        var results = h('div', { class: 'results' });
        var timer = null;

        function run() {
            var text = input.value;
            results.innerHTML = '';
            if (!util.searchKey(text)) {
                results.appendChild(h('div', { class: 'empty', text: 'Escribe o dicta con el micrófono del teclado para buscar en todo el catálogo.' }));
                return;
            }
            var counts = D.catalog.counts();
            if (!counts.live && !counts.movie && !counts.series) {
                results.appendChild(h('div', { class: 'empty', text: D.catalog.status().running ? 'El catálogo se está descargando. Vuelve a buscar en un momento.' : 'Aún no hay catálogo local. Actualízalo desde Ajustes.' }));
                return;
            }
            var any = false;
            [['live', 'TV en vivo'], ['movie', 'Películas'], ['series', 'Series']].forEach(function (pair) {
                var found = D.catalog.search(text, pair[0], 40);
                if (!found.length) return;
                any = true;
                results.appendChild(h('div', { class: 'shelf' }, h('h3', { text: pair[1] }),
                    h('div', { class: 'row' }, found.map(function (c) {
                        return ui.contentCard(c, function () { app().go('detail', { content: c }); });
                    }))));
            });
            if (!any) results.appendChild(h('div', { class: 'empty', text: 'Sin resultados para «' + text.trim() + '».' }));
        }

        input.addEventListener('input', function () { clearTimeout(timer); timer = setTimeout(run, 250); });
        input.addEventListener('keydown', function (e) {
            if (e.keyCode === 13) { e.preventDefault(); clearTimeout(timer); run(); input.blur(); var first = results.querySelector('.f'); if (first) D.nav.focus(first); }
        });
        run();

        return {
            el: h('div', { class: 'screen with-bar' }, h('div', { class: 'page scroll-y' }, h('h2', { text: 'Buscar', style: 'margin-bottom:12px' }), input, results)),
            tab: 'search', ready: true, destroy: function () { clearTimeout(timer); },
            focusAfterReady: function () { return input; }
        };
    }

    // ---------- Detalle ----------

    function flatten(seasons) {
        var out = [];
        seasons.forEach(function (s) { s.episodes.forEach(function (e) { out.push(e); }); });
        return out;
    }

    function detail(params) {
        var content = params.content;
        var client = ensureClient();
        var live = content.kind === 'live';
        var movie = content.kind === 'movie';
        var info = h('div', { class: 'info' });
        var backdrop = h('div', { class: 'backdrop' });
        var poster = h('div', { class: 'poster' + (live ? ' live' : '') }, ui.image(content.cover, content.title));
        var buttons = h('div', { class: 'buttons' });
        var factsEl = h('div', { class: 'facts' });
        var plotEl = h('div', { class: 'plot', text: content.plot || '' });
        var creditsEl = h('div', {});
        var episodesEl = h('div', {});
        var details = {}, seriesInfo = null, season = null;

        function play(item, startMs, next) {
            app().go('player', { content: item, startMs: startMs || 0, next: next || null });
        }

        function shelfButtons() {
            var list = [];
            [['favorites', 'Favoritos'], ['planned', 'Para ver']].forEach(function (pair) {
                var b = ui.button(store().isSaved(pair[0], content) ? '✓ ' + pair[1] : '+ ' + pair[1], function () {
                    var on = store().toggleSaved(pair[0], content);
                    b.textContent = (on ? '✓ ' : '+ ') + pair[1];
                    ui.toast(on ? 'Guardado en ' + pair[1] : 'Quitado de ' + pair[1]);
                });
                list.push(b);
            });
            return list;
        }

        function drawFacts() {
            var parts = [util.KIND_LABEL[content.kind]];
            if (details.year) parts.push(details.year);
            if (details.duration) parts.push(details.duration);
            if (details.rating) parts.push('★ ' + details.rating.toFixed(1));
            if (details.genre) parts.push(details.genre);
            factsEl.textContent = parts.join(' · ');
            plotEl.textContent = details.plot || content.plot || '';
            creditsEl.innerHTML = '';
            if (details.director) creditsEl.appendChild(h('div', { class: 'credit', text: 'Dirección: ' + details.director }));
            if (details.cast) creditsEl.appendChild(h('div', { class: 'credit', text: 'Reparto: ' + details.cast.slice(0, 160) }));
            if (details.backdrop) backdrop.style.backgroundImage = 'url("' + details.backdrop.replace(/"/g, '%22') + '")';
        }

        function drawButtons() {
            buttons.innerHTML = '';
            if (live) {
                buttons.appendChild(ui.button('Ver en vivo', function () { play(content, 0); }, true));
            } else if (movie) {
                var p = store().progressOf(content);
                if (p && !p.finished && p.positionMs > 0) {
                    buttons.appendChild(ui.button('Continuar ' + util.clock(p.positionMs), function () { play(content, p.positionMs); }, true));
                    buttons.appendChild(ui.button('Desde el inicio', function () { play(content, 0); }));
                } else {
                    buttons.appendChild(ui.button(p && p.finished ? 'Ver otra vez' : 'Reproducir', function () { play(content, 0); }, true));
                }
            } else if (seriesInfo) {
                var all = flatten(seriesInfo.seasons);
                var plan = continuePlan(all);
                if (plan) {
                    buttons.appendChild(ui.button(plan.label, function () { play(plan.episode, plan.startMs, nextOf(all, plan.episode)); }, true));
                }
            }
            shelfButtons().forEach(function (b) { buttons.appendChild(b); });
        }

        /** «Continuar», «Siguiente» o «Reproducir» según lo último que se vio de la Serie. */
        function continuePlan(all) {
            if (!all.length) return null;
            var progress = store().episodeProgress(content.id);
            var last = null;
            Object.keys(progress).forEach(function (id) {
                if (!last || progress[id].updatedAt > last.updatedAt) last = progress[id];
            });
            if (last) {
                var idx = -1;
                all.forEach(function (e, i) { if (e.id === last.content.id) idx = i; });
                if (idx >= 0) {
                    if (!last.finished && last.positionMs > 0) {
                        return { episode: all[idx], startMs: last.positionMs, label: 'Continuar ' + util.episodeTag(all[idx]) + ' · ' + util.clock(last.positionMs) };
                    }
                    if (last.finished && all[idx + 1]) {
                        return { episode: all[idx + 1], startMs: 0, label: 'Siguiente ' + util.episodeTag(all[idx + 1]) };
                    }
                }
            }
            return { episode: all[0], startMs: 0, label: 'Reproducir ' + util.episodeTag(all[0]) };
        }

        function nextOf(all, episode) {
            for (var i = 0; i < all.length; i++) if (all[i].id === episode.id) return all[i + 1] || null;
            return null;
        }

        function drawEpisodes() {
            episodesEl.innerHTML = '';
            if (!seriesInfo || !seriesInfo.seasons.length) return;
            var all = flatten(seriesInfo.seasons);
            var progress = store().episodeProgress(content.id);
            var chips = h('div', { class: 'seasons' }, seriesInfo.seasons.map(function (s) {
                return ui.focusable(h('div', { class: 'chip' + (s.season === season ? ' current' : ''), text: 'Temporada ' + s.season }), function () {
                    season = s.season; drawEpisodes(); focusSeasonChip();
                });
            }));
            episodesEl.appendChild(chips);
            var chosen = seriesInfo.seasons.filter(function (s) { return s.season === season; })[0] || seriesInfo.seasons[0];
            chosen.episodes.forEach(function (ep) {
                var extra = seriesInfo.extras[ep.id] || {};
                var pr = progress[ep.id];
                var bar = null;
                if (pr && !pr.finished && pr.positionMs > 0 && extra.minutes) {
                    bar = h('div', { class: 'prog' }, h('i', { style: 'width:' + Math.min(100, Math.round(100 * pr.positionMs / (extra.minutes * 60000))) + '%' }));
                }
                var label = ep.title.split(' · ').slice(2).join(' · ') || 'Episodio';
                episodesEl.appendChild(ui.focusable(h('div', { class: 'episode' },
                    h('div', { class: 'thumb' }, ui.image(extra.thumb || ep.cover, ''), bar),
                    h('div', { class: 'txt' },
                        h('div', { class: 't', text: 'E' + ep.episode + ' · ' + label }),
                        h('div', { class: 'd', text: [extra.minutes ? extra.minutes + ' min' : '', extra.plot || ''].filter(Boolean).join(' · ') })),
                    pr && pr.finished ? h('div', { class: 'seen', text: '✓ Visto' }) : null),
                    function () { play(ep, pr && !pr.finished ? pr.positionMs : 0, nextOf(all, ep)); }));
            });
        }

        function focusSeasonChip() {
            var chip = episodesEl.querySelector('.chip.current');
            if (chip) D.nav.focus(chip);
        }

        info.appendChild(h('h1', { text: content.title }));
        info.appendChild(factsEl);
        info.appendChild(plotEl);
        info.appendChild(creditsEl);
        info.appendChild(buttons);
        info.appendChild(episodesEl);
        drawFacts();
        drawButtons();

        if (movie && client) {
            client.movieDetails(content).then(function (d) { details = d; drawFacts(); }).catch(function () {});
        }
        if (content.kind === 'series' && client) {
            buttons.appendChild(h('div', { class: 'muted', text: 'Cargando temporadas…' }));
            client.seriesInfo(content).then(function (si) {
                seriesInfo = si; details = si.details; season = si.seasons.length ? si.seasons[0].season : null;
                var plan = continuePlan(flatten(si.seasons));
                if (plan) season = seasonOf(si, plan.episode) || season;
                drawFacts(); drawButtons(); drawEpisodes();
            }).catch(function (e) {
                buttons.innerHTML = '';
                buttons.appendChild(h('div', { class: 'error', text: e.message || xtream.GENERIC_FAILURE }));
                shelfButtons().forEach(function (b) { buttons.appendChild(b); });
            });
        }

        function seasonOf(si, episode) {
            var found = null;
            si.seasons.forEach(function (s) { s.episodes.forEach(function (e) { if (e.id === episode.id) found = s.season; }); });
            return found;
        }

        return {
            el: h('div', { class: 'screen detail scroll-y' }, backdrop, h('div', { class: 'veil' }),
                h('div', { class: 'body' }, poster, info)),
            ready: true,
            focusAfterReady: function () { return buttons.querySelector('.f'); }
        };
    }

    // ---------- Reproductor ----------

    function player(params) {
        var content = params.content;
        var client = ensureClient();
        var live = content.kind === 'live';
        var video = h('video', { autoplay: 'autoplay' });
        var osdTitle = h('div', { class: 't', text: content.title });
        var timeEl = h('span', {}), totalEl = h('span', {});
        var deltaEl = h('span', { class: 'delta' });
        var barEl = h('i');
        var seek = D.seek.planner();
        var commitTimer = null, osdVisible = true;
        var thumbEl = h('b', { class: 'thumb' });
        var trackEl = h('div', { class: 'track' }, barEl, thumbEl);
        // Con el puntero mágico se puede tocar la barra para ir a ese punto.
        trackEl.addEventListener('click', function (e) {
            var d = video.duration;
            if (live || !d || !isFinite(d)) return;
            var box = trackEl.getBoundingClientRect();
            video.currentTime = d * Math.min(1, Math.max(0, (e.clientX - box.left) / box.width));
            showOsd();
        });
        // En pausa se ve un Play grande; con el puntero se toca para reanudar.
        var pausedIcon = h('div', { class: 'paused-icon hidden', text: '▶' });
        pausedIcon.addEventListener('click', function () { toggle(); });
        var osd = h('div', { class: 'osd' }, osdTitle,
            live ? h('div', { class: 'live-badge', text: 'EN VIVO' })
                : h('div', { class: 'line' }, timeEl, deltaEl, trackEl, totalEl));
        var status = h('div', { class: 'status hidden' });
        var failure = h('div', { class: 'failure hidden' });
        var hideTimer = null, saveTimer = null, stallTimer = null, ended = false, leaving = false;

        function showOsd() {
            osdVisible = true;
            osd.classList.remove('off');
            clearTimeout(hideTimer);
            // Se ocultan solos a los 4 s, salvo en pausa o con un salto a medias.
            hideTimer = setTimeout(function () { if (!video.paused && seek.pending() === 0) hideOsd(); }, 4000);
        }

        function hideOsd() {
            osdVisible = false;
            osd.classList.add('off');
            clearTimeout(hideTimer);
        }

        function setStatus(text) {
            status.textContent = text || '';
            status.classList.toggle('hidden', !text);
        }

        function fail(message) {
            setStatus('');
            clearTimeout(stallTimer);
            failure.innerHTML = '';
            failure.appendChild(h('p', { class: 'error', text: message }));
            var retry = ui.button('Reintentar', function () { start(); }, true);
            failure.appendChild(retry);
            failure.appendChild(ui.button('Volver', function () { app().back(); }));
            failure.classList.remove('hidden');
            D.nav.focus(retry);
        }

        function describe(err) {
            // MediaError: 1 abortado, 2 red, 3 decodificación, 4 formato o fuente no soportada.
            var code = err && err.code;
            if (code === 2) return 'No se pudo conectar con el servidor de video. Revisa tu conexión o consulta al proveedor.';
            if (code === 3) return 'Este video llegó dañado o en un formato que la TV no puede reproducir.';
            if (code === 4) return 'El proveedor no entregó una señal que la TV pueda reproducir. Puedes reintentar o volver.';
            return 'La señal del proveedor falló. Puedes reintentar o volver.';
        }

        function start() {
            failure.classList.add('hidden');
            ended = false;
            if (!client) return fail(xtream.GENERIC_FAILURE);
            setStatus('Conectando con el proveedor…');
            clearTimeout(stallTimer);
            // Si en 25 s no llega imagen, se avisa en vez de quedarse congelado.
            stallTimer = setTimeout(function () {
                if (video.readyState < 3) fail('El proveedor tarda demasiado en responder. Puedes reintentar o volver.');
            }, 25000);
            video.src = client.streamUrl(content);
            video.load();
            var startAt = params.startMs || 0;
            var seek = function () {
                video.removeEventListener('loadedmetadata', seek);
                if (!live && startAt > 0) { try { video.currentTime = startAt / 1000; } catch (e) { /* sin posición */ } }
            };
            video.addEventListener('loadedmetadata', seek);
            var p = video.play();
            if (p && p.catch) p.catch(function () {});
            if (live) store().saveProgress(content, 0, false);
        }

        function saveNow(finished) {
            if (live) return;
            if (finished) store().saveProgress(content, 0, true);
            else if (video.currentTime > 0) store().saveProgress(content, video.currentTime * 1000, false);
        }

        video.addEventListener('playing', function () { setStatus(''); clearTimeout(stallTimer); failure.classList.add('hidden'); showOsd(); });
        video.addEventListener('waiting', function () { setStatus(video.currentTime > 0 || live ? 'La señal va lenta. Cargando…' : 'Cargando video…'); });
        video.addEventListener('canplay', function () { setStatus(''); });
        video.addEventListener('pause', showOsd);
        video.addEventListener('error', function () { fail(describe(video.error)); });
        video.addEventListener('ended', function () {
            if (live || ended) return;
            ended = true;
            saveNow(true);
            if (params.next && !leaving) {
                // Pasa solo al siguiente episodio.
                leaving = true;
                app().replace('player', { content: params.next, startMs: 0, next: null });
            } else {
                app().back();
            }
        });
        function paintBar() {
            if (live) return;
            var d = video.duration;
            var known = d && isFinite(d);
            var pending = seek.pending();
            var shown = pending !== 0 ? seek.preview(video.currentTime * 1000, known ? d * 1000 : 0) : video.currentTime * 1000;
            timeEl.textContent = util.clock(shown);
            timeEl.style.color = pending !== 0 ? 'var(--ocre)' : '';
            deltaEl.textContent = pending !== 0 ? (pending > 0 ? '+' : '−') + Math.abs(pending) / 1000 + ' s' : '';
            if (known) {
                totalEl.textContent = util.clock(d * 1000);
                var pct = Math.min(100, 100 * shown / (d * 1000));
                barEl.style.width = pct + '%';
                thumbEl.style.left = pct + '%';
                thumbEl.classList.toggle('big', pending !== 0);
            }
        }
        video.addEventListener('timeupdate', paintBar);
        video.addEventListener('playing', function () { pausedIcon.classList.add('hidden'); });
        video.addEventListener('pause', function () { if (!ended) pausedIcon.classList.remove('hidden'); });

        saveTimer = setInterval(function () { if (!video.paused) saveNow(false); }, 5000);

        /** Suma un salto de 10 s (más si se mantiene la tecla); se aplica junto cuando se deja de pulsar. */
        function pressSeek(direction, isRepeat) {
            showOsd();
            if (live || !isFinite(video.duration)) return;
            if (!seek.press(direction, isRepeat, Date.now())) return;
            paintBar();
            clearTimeout(commitTimer);
            commitTimer = setTimeout(commitSeek, D.seek.COMMIT_DELAY_MS);
        }

        function commitSeek() {
            var d = video.duration;
            var to = seek.commit(video.currentTime * 1000, isFinite(d) ? d * 1000 : 0);
            if (to != null) { try { video.currentTime = to / 1000; } catch (e) { /* sin posición */ } }
            paintBar();
            showOsd();
        }

        function toggle() { if (video.paused) video.play(); else video.pause(); showOsd(); }

        // El video manda: el foco de botones solo se usa cuando hay un fallo en pantalla.
        function onKey(action, event) {
            if (!failure.classList.contains('hidden')) return false;
            var repeat = !!(event && event.repeat);
            if (action === 'back') {
                // Primero se ocultan los controles; con ellos ocultos, Atrás sale del video.
                if (D.seek.backAction(osdVisible, seek.pending() !== 0) === 'hide') {
                    seek.cancel(); clearTimeout(commitTimer); paintBar(); hideOsd();
                    return true;
                }
                return false;
            }
            if (action === 'ok' || action === 'playpause') {
                if (repeat) return true;
                if (seek.pending() !== 0) { clearTimeout(commitTimer); commitSeek(); } // OK aplica el salto al instante
                else toggle();
                return true;
            }
            if (action === 'play') { video.play(); showOsd(); return true; }
            if (action === 'pause') { video.pause(); showOsd(); return true; }
            if (action === 'left' || action === 'rewind') { pressSeek(-1, repeat); return true; }
            if (action === 'right' || action === 'forward') { pressSeek(1, repeat); return true; }
            // ↑ con los controles a la vista los quita (igual que Atrás); ocultos, muestra la barra de avance.
            if (action === 'up') { if (osdVisible) { seek.cancel(); clearTimeout(commitTimer); paintBar(); hideOsd(); } else showOsd(); return true; }
            if (action === 'down') { if (!osdVisible) showOsd(); return true; }
            if (action === 'stop') { app().back(); return true; }
            return false;
        }

        start();
        showOsd();

        return {
            el: h('div', { class: 'screen player' }, video, pausedIcon, osd, status, failure),
            ready: true, onKey: onKey, fullscreen: true,
            destroy: function () {
                leaving = true;
                clearTimeout(hideTimer); clearTimeout(stallTimer); clearTimeout(commitTimer); clearInterval(saveTimer);
                if (!ended) saveNow(false);
                try { video.pause(); video.removeAttribute('src'); video.load(); } catch (e) { /* ya liberado */ }
            }
        };
    }

    // ---------- Ajustes ----------

    function settings() {
        var info = h('div', { class: 'muted', style: 'margin-bottom:24px' });

        function drawInfo() {
            var c = D.catalog.counts();
            var s = D.catalog.status();
            info.textContent = s.running
                ? 'Descargando el catálogo… ' + s.done + ' de ' + s.total + ' categorías'
                : 'Catálogo local: ' + c.live + ' canales · ' + c.movie + ' películas · ' + c.series + ' series';
        }
        D.catalog.onStatus(drawInfo);
        drawInfo();

        var el = h('div', { class: 'screen with-bar' }, h('div', { class: 'page scroll-y' },
            h('h2', { text: 'Ajustes', style: 'margin-bottom:12px' }),
            h('h3', { text: 'Catálogo' }), info,
            h('div', { class: 'buttons', style: 'margin-top:0' },
                ui.button('Actualizar catálogo', function () { app().refreshCatalog(true); ui.toast('Descargando el catálogo…'); }, true),
                ui.button('Cambiar de proveedor', function () { app().go('connect', { cancel: true }); })),
            h('h3', { text: 'Perfiles y sesión', style: 'margin-top:26px' }),
            h('p', { class: 'muted', style: 'margin:6px 0 14px', text: 'Perfil actual: ' + store().activeProfileName() + '. Para cambiar de perfil, agregar otro o cambiarle el nombre, abre la lista de perfiles.' }),
            h('div', { class: 'buttons', style: 'margin-top:0' },
                ui.button('Perfiles', function () { app().go('profiles', {}); }, true),
                ui.button('Cerrar sesión', function () { app().go('profiles', { confirm: 'logout' }); })),
            h('h3', { text: 'Acerca de', style: 'margin-top:30px' }),
            h('p', { class: 'muted', text: 'Dingo IPTV para webOS · versión ' + D.VERSION + ' · Apache 2.0. Es solo un reproductor: no incluye canales ni listas. Tus datos se quedan en esta TV.' })));
        return { el: el, tab: 'settings', ready: true, destroy: function () { D.catalog.offStatus(drawInfo); } };
    }

    D.screens = { connect: connect, profiles: profilePicker, home: home, browse: browse, search: search, detail: detail, player: player, settings: settings };
    D.scopeId = scopeId;
})(window);
