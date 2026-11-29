// Teclas del control remoto y navegación espacial entre elementos con la clase .f
(function (root) {
    'use strict';

    // keyCode → acción. 461 es "Atrás" del control LG; 8 y 27 sirven al probar en un navegador.
    var KEYS = {
        37: 'left', 38: 'up', 39: 'right', 40: 'down', 13: 'ok',
        461: 'back', 8: 'back', 27: 'back', 10009: 'back',
        415: 'play', 19: 'pause', 413: 'stop', 417: 'forward', 412: 'rewind', 179: 'playpause'
    };

    var handler = null; // lo fija la pantalla activa: fn(action, event) → true si lo atendió
    var scopeEl = function () { return document.getElementById('app'); };

    function visible(el) { return el.offsetWidth > 0 && el.offsetHeight > 0; }

    function candidates() {
        var all = scopeEl().querySelectorAll('.f');
        var out = [];
        for (var i = 0; i < all.length; i++) if (visible(all[i])) out.push(all[i]);
        return out;
    }

    function scrollParent(el) {
        for (var p = el.parentElement; p && p !== document.body; p = p.parentElement) {
            var cs = getComputedStyle(p);
            if (/(auto|scroll)/.test(cs.overflowY) || /(auto|scroll)/.test(cs.overflowX)) return p;
        }
        return null;
    }

    /** Hace visible el elemento dentro de sus contenedores con scroll (scrollIntoView con opciones no existe en TV viejas). */
    function reveal(el) {
        var margin = 40;
        for (var p = scrollParent(el); p; p = scrollParent(p)) {
            var r = el.getBoundingClientRect();
            var b = p.getBoundingClientRect();
            if (r.top < b.top + margin) p.scrollTop -= b.top + margin - r.top;
            else if (r.bottom > b.bottom - margin) p.scrollTop += r.bottom - b.bottom + margin;
            if (r.left < b.left + margin) p.scrollLeft -= b.left + margin - r.left;
            else if (r.right > b.right - margin) p.scrollLeft += r.right - b.right + margin;
        }
    }

    function focus(el) {
        if (!el) return false;
        el.focus();
        reveal(el);
        return true;
    }

    function move(dir) {
        var cur = document.activeElement;
        var list = candidates();
        if (!cur || cur === document.body || !cur.classList.contains('f') || !visible(cur)) return focus(list[0]);
        var c = cur.getBoundingClientRect();
        var cx = c.left + c.width / 2, cy = c.top + c.height / 2;
        var best = null, bestScore = Infinity;
        list.forEach(function (el) {
            if (el === cur) return;
            var r = el.getBoundingClientRect();
            var x = r.left + r.width / 2, y = r.top + r.height / 2;
            var dx = x - cx, dy = y - cy, main, cross;
            if (dir === 'right') { if (r.left < c.right - c.width * 0.5 && dx <= 0) return; main = dx; cross = Math.abs(dy); }
            else if (dir === 'left') { if (r.right > c.left + c.width * 0.5 && dx >= 0) return; main = -dx; cross = Math.abs(dy); }
            else if (dir === 'down') { if (r.top < c.bottom - c.height * 0.5 && dy <= 0) return; main = dy; cross = Math.abs(dx); }
            else { if (r.bottom > c.top + c.height * 0.5 && dy >= 0) return; main = -dy; cross = Math.abs(dx); }
            if (main <= 0) return;
            var score = main + cross * 2.5;
            if (score < bestScore) { bestScore = score; best = el; }
        });
        return best ? focus(best) : false;
    }

    function onKey(e) {
        var action = KEYS[e.keyCode];
        if (!action) return;
        var target = e.target;
        var typing = target && target.tagName === 'INPUT' && target.type !== 'button';
        // Dentro de un campo de texto: izquierda/derecha mueven el cursor, Atrás sale del campo si está vacío.
        if (typing && (action === 'left' || action === 'right')) return;
        if (typing && action === 'back' && e.keyCode === 8 && target.value) return;

        if (handler && handler(action, e) === true) { e.preventDefault(); return; }

        if (action === 'ok') {
            if (typing) return; // Enter en un campo lo maneja el propio campo
            if (target && target.classList && target.classList.contains('f')) { e.preventDefault(); target.click(); }
            return;
        }
        if (action === 'left' || action === 'right' || action === 'up' || action === 'down') {
            e.preventDefault();
            move(action);
            return;
        }
        if (action === 'back') { e.preventDefault(); if (root.Dingo.app) root.Dingo.app.back(); }
    }

    document.addEventListener('keydown', onKey, true);

    root.Dingo = root.Dingo || {};
    root.Dingo.nav = {
        focus: focus,
        reveal: reveal,
        setHandler: function (fn) { handler = fn; },
        first: function (container) {
            var el = (container || scopeEl()).querySelector('.f');
            return focus(el);
        },
        move: move
    };
})(window);
