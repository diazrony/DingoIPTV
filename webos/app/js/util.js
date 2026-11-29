// Utilidades puras (sin DOM): se pueden probar con Node. Código ES5/ES6 básico para TV antiguas.
(function (root) {
    'use strict';

    var MARKS = /[̀-ͯ]+/g;
    var SPACES = /\s+/g;

    /** Minúsculas, sin acentos y con espacios simples: "Película  ÁCCIÓN" → "pelicula accion". */
    function searchKey(text) {
        var s = String(text == null ? '' : text);
        if (s.normalize) s = s.normalize('NFD');
        return s.replace(MARKS, '').toLowerCase().replace(SPACES, ' ').trim();
    }

    /** "02:15:00" o "135" → minutos; 0 si no se entiende. */
    function minutesOf(raw) {
        var s = String(raw == null ? '' : raw).trim();
        var m = /^([0-9]{1,2}):([0-9]{2})(:[0-9]{2})?$/.exec(s);
        if (m) return parseInt(m[1], 10) * 60 + parseInt(m[2], 10);
        var n = parseInt(s, 10);
        return isNaN(n) || String(n) !== s ? 0 : n;
    }

    /** Minutos → "2 h 15 min" o "45 min"; vacío si no hay dato. */
    function formatDuration(raw) {
        var minutes = minutesOf(raw);
        if (minutes <= 0) return '';
        if (minutes < 60) return minutes + ' min';
        if (minutes % 60 === 0) return (minutes / 60) + ' h';
        return Math.floor(minutes / 60) + ' h ' + (minutes % 60) + ' min';
    }

    function pad(n) { return n < 10 ? '0' + n : String(n); }

    /** Milisegundos → "1:05:09" o "5:09". */
    function clock(ms) {
        var total = Math.max(0, Math.floor(ms / 1000));
        var h = Math.floor(total / 3600);
        var m = Math.floor((total % 3600) / 60);
        var s = total % 60;
        return h > 0 ? h + ':' + pad(m) + ':' + pad(s) : m + ':' + pad(s);
    }

    /** Primer valor no vacío entre los nombres dados. */
    function pick(obj, names) {
        if (!obj) return '';
        for (var i = 0; i < names.length; i++) {
            var v = obj[names[i]];
            if (v == null) continue;
            v = String(v).trim();
            if (v && v !== 'null') return v;
        }
        return '';
    }

    var KIND_LABEL = { live: 'Canal', movie: 'Película', series: 'Serie', episode: 'Episodio' };

    /** "T1 E3" si el título del episodio lo trae; si no, solo el número de episodio. */
    function episodeTag(content) {
        var m = /T(\d+) E(\d+)/.exec(content.title || '');
        return m ? 'T' + m[1] + ' E' + m[2] : 'Episodio ' + content.episode;
    }

    /**
     * Últimos vistos: lo más reciente primero y cada Serie una sola vez, con su Episodio más reciente.
     * `rows` debe venir ordenado del más reciente al más antiguo.
     */
    function latestPerSeries(rows) {
        var seen = {};
        return rows.filter(function (row) {
            var c = row.content;
            if (c.kind !== 'episode') return true;
            if (seen[c.seriesId]) return false;
            seen[c.seriesId] = true;
            return true;
        });
    }

    /** Lo que dice cada tarjeta de Últimos vistos. */
    function recentSubtitle(entry) {
        var c = entry.content;
        if (c.kind === 'live') return 'En vivo';
        if (c.kind === 'episode') {
            if (entry.finished) return episodeTag(c) + '\nSigue el siguiente';
            if (entry.positionMs > 0) return episodeTag(c) + '\nContinuar ' + clock(entry.positionMs);
            return episodeTag(c);
        }
        if (entry.finished) return 'Visto';
        if (entry.positionMs > 0) return 'Continuar ' + clock(entry.positionMs);
        return 'Volver a abrir';
    }

    var MAX_PROFILE_NAME = 30;

    /** Sin espacios de más y con el largo permitido. */
    function cleanProfileName(raw) {
        return String(raw == null ? '' : raw).trim().replace(SPACES, ' ').slice(0, MAX_PROFILE_NAME);
    }

    /** Qué corregir en el nombre de un Perfil, o null si está bien. `others`: nombres de los demás perfiles. */
    function checkProfileName(raw, others) {
        var name = cleanProfileName(raw);
        if (!name) return 'Escribe un nombre para el perfil.';
        var dup = (others || []).some(function (o) { return String(o).toLowerCase() === name.toLowerCase(); });
        return dup ? 'Ya hay un perfil con ese nombre. Elige otro.' : null;
    }

    function profileInitial(name) {
        var n = cleanProfileName(name);
        return n ? n.charAt(0).toUpperCase() : '?';
    }

    /** Índice estable de color (0 hasta count-1) para el avatar de ese nombre. */
    function profileColorIndex(name, count) {
        var n = cleanProfileName(name).toLowerCase(), sum = 0;
        for (var i = 0; i < n.length; i++) sum += n.charCodeAt(i);
        return sum % count;
    }

    var api = {
        MAX_PROFILE_NAME: MAX_PROFILE_NAME, cleanProfileName: cleanProfileName, checkProfileName: checkProfileName,
        profileInitial: profileInitial, profileColorIndex: profileColorIndex,
        searchKey: searchKey, minutesOf: minutesOf, formatDuration: formatDuration, clock: clock,
        pick: pick, episodeTag: episodeTag, latestPerSeries: latestPerSeries,
        recentSubtitle: recentSubtitle, KIND_LABEL: KIND_LABEL
    };
    if (typeof module !== 'undefined' && module.exports) module.exports = api;
    else { root.Dingo = root.Dingo || {}; root.Dingo.util = api; }
})(typeof window !== 'undefined' ? window : this);
