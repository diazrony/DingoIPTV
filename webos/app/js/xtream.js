// Cliente de la API tipo Xtream (player_api.php). Las partes puras se prueban con Node.
(function (root) {
    'use strict';
    var util = typeof require === 'function' && typeof module !== 'undefined' ? require('./util.js') : root.Dingo.util;

    var DIGITS = /^[0-9]+$/;
    var YEAR = /(19|20)[0-9]{2}/;
    var MAX_CHARS = 25000000;
    var REVIEW_ACCOUNT = 'Revisa los datos y el estado de tu cuenta con el proveedor.';
    var GENERIC_FAILURE = 'No se pudo cargar. Revisa la conexión o consulta al proveedor.';

    function ProviderError(message) {
        this.name = 'ProviderError';
        this.message = message;
    }
    ProviderError.prototype = Object.create(Error.prototype);

    function encode(text) { return encodeURIComponent(text); }

    /** Valida los datos de acceso: solo HTTPS, sin credenciales, consulta ni fragmento en la dirección. */
    function makeAccount(server, user, password) {
        server = String(server || '').trim();
        user = String(user || '').trim();
        password = String(password || '');
        var m = /^https:\/\/([^\/?#@\s]+)(\/[^?#\s]*)?$/i.exec(server);
        if (!m || !user || !password) throw new ProviderError('Revisa el servidor, el usuario y la contraseña.');
        return { server: server.replace(/\/+$/, ''), user: user, password: password };
    }

    /** Deja la dirección lista: sin espacios y con https:// si la persona no lo escribió (cada letra cuesta con un control remoto). */
    function normalizeServer(raw) {
        var t = String(raw == null ? '' : raw).trim();
        if (!t || /^https:\/\/$/i.test(t)) return '';
        return t.indexOf('://') >= 0 ? t : 'https://' + t;
    }

    /** Qué corregir en cada campo del formulario; null si el campo está bien. */
    function checkConnect(rawServer, user, password) {
        var server = normalizeServer(rawServer);
        var serverError = null;
        if (!server) serverError = 'Escribe la dirección del servidor, por ejemplo tv.miproveedor.com:8443.';
        else if (/^http:\/\//i.test(server)) serverError = 'Debe empezar con https://. Las direcciones http:// no se admiten.';
        else {
            try { makeAccount(server, 'u', 'p'); } catch (e) { serverError = 'La dirección del servidor no es válida. Escribe solo el servidor, sin ? ni #.'; }
        }
        var res = {
            server: serverError,
            user: String(user || '').trim() ? null : 'Escribe el usuario que te dio tu proveedor.',
            password: password ? null : 'Escribe la contraseña.'
        };
        res.any = !!(res.server || res.user || res.password);
        return res;
    }

    function accountId(account) { return account.server + '\n' + account.user; }

    function apiUrl(account, action, field, value) {
        var url = account.server + '/player_api.php?username=' + encode(account.user) + '&password=' + encode(account.password);
        if (action) url += '&action=' + encode(action);
        if (value) url += '&' + encode(field) + '=' + encode(value);
        return url;
    }

    /** URL de reproducción de películas, series y episodios. */
    function streamUrl(account, content) {
        var ext = content.kind === 'live' ? 'm3u8'
            : /^[A-Za-z0-9]{1,8}$/.test(content.extension || '') ? content.extension : 'mp4';
        var folder = content.kind === 'episode' ? 'series' : content.kind;
        return account.server + '/' + folder + '/' + encode(account.user) + '/' + encode(account.password) + '/' + encode(content.id) + '.' + ext;
    }

    function actionOf(kind) { return kind === 'live' ? 'live' : kind === 'movie' ? 'vod' : 'series'; }

    function parseCategories(list) {
        var out = [];
        (Array.isArray(list) ? list : []).forEach(function (it) {
            var id = it && it.category_id != null ? String(it.category_id) : '';
            if (id) out.push({ id: id, name: String(it.category_name || '') });
        });
        return out;
    }

    function parseContents(kind, list) {
        var out = [];
        var isSeries = kind === 'series';
        (Array.isArray(list) ? list : []).forEach(function (e) {
            if (!e) return;
            var id = String(e[isSeries ? 'series_id' : 'stream_id'] == null ? '' : e[isSeries ? 'series_id' : 'stream_id']);
            if (!DIGITS.test(id)) return;
            out.push({
                kind: kind, id: id, title: e.name ? String(e.name) : 'Sin título',
                extension: e.container_extension ? String(e.container_extension) : '',
                episode: parseInt(e.num, 10) || 0,
                cover: String((isSeries ? e.cover : e.stream_icon) || ''),
                plot: e.plot ? String(e.plot) : '',
                seriesId: '', seriesTitle: ''
            });
        });
        return out;
    }

    function parseDetails(info) {
        if (!info) return {};
        var backdrop = Array.isArray(info.backdrop_path) ? String(info.backdrop_path[0] || '') : String(info.backdrop_path || '');
        if (backdrop.indexOf('http') !== 0) backdrop = '';
        var rating = parseFloat(util.pick(info, ['rating']));
        var year = YEAR.exec(util.pick(info, ['releasedate', 'releaseDate', 'release_date', 'year']));
        return {
            plot: util.pick(info, ['plot', 'description']),
            genre: util.pick(info, ['genre']),
            year: year ? year[0] : '',
            rating: rating > 0 ? rating : null,
            duration: util.formatDuration(util.pick(info, ['duration', 'episode_run_time'])),
            cast: util.pick(info, ['cast', 'actors']),
            director: util.pick(info, ['director']),
            country: util.pick(info, ['country']),
            backdrop: backdrop
        };
    }

    /** El Proveedor entrega los episodios como objeto por temporada o como lista; se aceptan ambos. */
    function eachSeasonList(raw, visit) {
        if (Array.isArray(raw)) {
            raw.forEach(function (entry, i) {
                if (Array.isArray(entry)) visit(entry, entry[0] && entry[0].season ? parseInt(entry[0].season, 10) : i + 1);
                else if (entry && typeof entry === 'object') visit([entry], parseInt(entry.season, 10) || 1);
            });
        } else if (raw && typeof raw === 'object') {
            Object.keys(raw).forEach(function (k) { visit(raw[k], parseInt(k, 10) || 1); });
        }
    }

    /** Devuelve [{season, episodes:[Content]}] ordenado por temporada y por episodio. */
    function parseEpisodes(raw, series) {
        var seasons = {};
        eachSeasonList(raw, function (list, season) {
            if (!Array.isArray(list)) return;
            list.forEach(function (v, i) {
                if (!v) return;
                var id = String(v.id == null ? '' : v.id);
                if (!DIGITS.test(id)) return;
                var number = parseInt(v.episode_num, 10) || i + 1;
                (seasons[season] = seasons[season] || []).push({
                    kind: 'episode', id: id,
                    title: series.title + ' · T' + season + ' E' + number + ' · ' + (v.title || 'Episodio'),
                    extension: v.container_extension ? String(v.container_extension) : '',
                    seriesId: series.id, seriesTitle: series.title, episode: number, cover: series.cover, plot: ''
                });
            });
        });
        return Object.keys(seasons).map(Number).sort(function (a, b) { return a - b; }).map(function (n) {
            return { season: n, episodes: seasons[n].sort(function (a, b) { return a.episode - b.episode; }) };
        });
    }

    /** Imagen, sinopsis y duración de cada episodio, por id de episodio. */
    function parseEpisodeExtras(raw) {
        var result = {};
        eachSeasonList(raw, function (list) {
            if (!Array.isArray(list)) return;
            list.forEach(function (v) {
                if (!v) return;
                var id = String(v.id == null ? '' : v.id);
                if (!DIGITS.test(id)) return;
                var info = v.info || {};
                var secs = parseInt(info.duration_secs, 10) || 0;
                var thumb = util.pick(info, ['movie_image']);
                result[id] = {
                    thumb: thumb.indexOf('http') === 0 ? thumb : '',
                    plot: util.pick(info, ['plot']),
                    minutes: secs > 0 ? Math.floor((secs + 30) / 60) : util.minutesOf(util.pick(info, ['duration']))
                };
            });
        });
        return result;
    }

    // ---- Transporte: petición directa y, si el navegador de la TV la bloquea, el servicio de webOS ----

    var SERVICE = 'luna://com.dingoiptv.tv.service/fetch';

    function viaService(url) {
        return new Promise(function (resolve, reject) {
            if (typeof PalmServiceBridge === 'undefined') return reject(new ProviderError(GENERIC_FAILURE));
            var bridge = new PalmServiceBridge();
            var timer = setTimeout(function () { reject(new ProviderError(GENERIC_FAILURE)); }, 30000);
            bridge.onservicecallback = function (raw) {
                clearTimeout(timer);
                var res;
                try { res = JSON.parse(raw); } catch (e) { return reject(new ProviderError(GENERIC_FAILURE)); }
                if (!res.returnValue) return reject(new ProviderError(res.errorText || GENERIC_FAILURE));
                resolve({ status: res.status, body: res.body });
            };
            bridge.call(SERVICE, JSON.stringify({ url: url }));
        });
    }

    function direct(url) {
        return new Promise(function (resolve, reject) {
            var xhr = new XMLHttpRequest();
            xhr.open('GET', url, true);
            xhr.timeout = 20000;
            xhr.onload = function () {
                if (xhr.responseText.length > MAX_CHARS) return reject(new ProviderError('El catálogo es demasiado grande. Elige una categoría.'));
                resolve({ status: xhr.status, body: xhr.responseText });
            };
            xhr.onerror = xhr.ontimeout = function () { reject({ network: true }); };
            xhr.send();
        });
    }

    var useService = false; // una vez que la petición directa falla por CORS, se sigue usando el servicio

    function transport(url) {
        if (useService) return viaService(url);
        return direct(url).catch(function (e) {
            if (e && e.network && typeof PalmServiceBridge !== 'undefined') {
                useService = true;
                return viaService(url);
            }
            throw e && e.network ? new ProviderError(GENERIC_FAILURE) : e;
        });
    }

    function request(account, action, field, value) {
        return transport(apiUrl(account, action, field, value)).then(function (reply) {
            if (reply.status === 200) return reply.body;
            if (reply.status === 401 || reply.status === 403) throw new ProviderError('El proveedor rechazó el acceso (' + reply.status + ').');
            throw new ProviderError('El servidor respondió con HTTP ' + reply.status + '.');
        });
    }

    function json(text) {
        try { return JSON.parse(text); } catch (e) { throw new ProviderError(GENERIC_FAILURE); }
    }

    function client(account) {
        return {
            account: account,
            verify: function () {
                return request(account).then(function (t) {
                    var info = json(t).user_info;
                    var status = info && info.status != null ? String(info.status) : 'Active';
                    if (!(info && parseInt(info.auth, 10) === 1 && status.toLowerCase() === 'active')) throw new ProviderError(REVIEW_ACCOUNT);
                });
            },
            categories: function (kind) {
                return request(account, 'get_' + actionOf(kind) + '_categories').then(function (t) { return parseCategories(json(t)); });
            },
            contents: function (kind, categoryId) {
                var action = kind === 'series' ? 'get_series' : 'get_' + actionOf(kind) + '_streams';
                return request(account, action, 'category_id', categoryId || '').then(function (t) { return parseContents(kind, json(t)); });
            },
            seriesInfo: function (series) {
                return request(account, 'get_series_info', 'series_id', series.id).then(function (t) {
                    var j = json(t);
                    return {
                        details: parseDetails(j.info),
                        seasons: parseEpisodes(j.episodes, series),
                        extras: parseEpisodeExtras(j.episodes)
                    };
                });
            },
            movieDetails: function (movie) {
                return request(account, 'get_vod_info', 'vod_id', movie.id).then(function (t) { return parseDetails(json(t).info); });
            },
            streamUrl: function (content) { return streamUrl(account, content); }
        };
    }

    var api = {
        ProviderError: ProviderError, makeAccount: makeAccount, normalizeServer: normalizeServer, checkConnect: checkConnect, accountId: accountId, apiUrl: apiUrl, streamUrl: streamUrl,
        parseCategories: parseCategories, parseContents: parseContents, parseDetails: parseDetails,
        parseEpisodes: parseEpisodes, parseEpisodeExtras: parseEpisodeExtras, client: client,
        REVIEW_ACCOUNT: REVIEW_ACCOUNT, GENERIC_FAILURE: GENERIC_FAILURE
    };
    if (typeof module !== 'undefined' && module.exports) module.exports = api;
    else { root.Dingo = root.Dingo || {}; root.Dingo.xtream = api; }
})(typeof window !== 'undefined' ? window : this);
