// Piezas de interfaz reutilizables.
(function (root) {
    'use strict';
    var util = root.Dingo.util;

    /** h('div', {class:'x', onclick:fn}, hijos…) */
    function h(tag, props) {
        var el = document.createElement(tag);
        var i, key;
        if (props) {
            for (key in props) {
                if (!Object.prototype.hasOwnProperty.call(props, key) || props[key] == null) continue;
                var v = props[key];
                if (key === 'class') el.className = v;
                else if (key === 'text') el.textContent = v;
                else if (key.indexOf('on') === 0) el.addEventListener(key.slice(2), v);
                else el.setAttribute(key, v);
            }
        }
        for (i = 2; i < arguments.length; i++) append(el, arguments[i]);
        return el;
    }

    function append(el, child) {
        if (child == null || child === false) return;
        if (Array.isArray(child)) child.forEach(function (c) { append(el, c); });
        else el.appendChild(typeof child === 'string' ? document.createTextNode(child) : child);
    }

    /** Hace seleccionable un elemento con el control remoto y el puntero mágico. */
    function focusable(el, onActivate) {
        el.classList.add('f');
        el.setAttribute('tabindex', '0');
        if (onActivate) el.addEventListener('click', onActivate);
        return el;
    }

    function button(label, onActivate, primary) {
        return focusable(h('div', { class: 'btn' + (primary ? ' primary' : ''), text: label }), onActivate);
    }

    function image(src, alt) {
        if (!src) return null;
        var img = h('img', { alt: alt || '' });
        img.onerror = function () { img.style.display = 'none'; };
        img.src = src;
        return img;
    }

    /** Tarjeta de contenido: portada (o logo si es un canal), título y subtítulo. */
    function card(opts) {
        var live = opts.live;
        var art = h('div', { class: 'art' }, image(opts.cover, opts.title), opts.problem ? h('div', { class: 'shade' }) : null);
        var el = h('div', { class: 'card' + (live ? ' live' : '') },
            art,
            h('div', { class: 'meta' },
                h('div', { class: 'name', text: opts.title }),
                opts.subtitle ? h('div', { class: 'sub' + (opts.problem ? ' warn' : ''), text: opts.subtitle }) : null));
        return focusable(el, opts.onClick);
    }

    function contentCard(content, onClick, subtitle) {
        var episode = content.kind === 'episode';
        return card({
            title: episode ? content.seriesTitle : content.title,
            subtitle: subtitle != null ? subtitle : util.KIND_LABEL[content.kind],
            cover: content.cover, live: content.kind === 'live', onClick: onClick
        });
    }

    var toastTimer = null;
    function toast(text) {
        var old = document.querySelector('.toast');
        if (old) old.parentNode.removeChild(old);
        var el = h('div', { class: 'toast', text: text });
        document.body.appendChild(el);
        clearTimeout(toastTimer);
        toastTimer = setTimeout(function () { if (el.parentNode) el.parentNode.removeChild(el); }, 2600);
    }

    /**
     * Campo pensado para el control remoto: etiqueta con número de paso siempre visible, ejemplo en gris,
     * ayuda debajo (que cambia a «Pulsa OK para escribir» al enfocar) y el error propio del campo.
     */
    function field(label, input, opts) {
        opts = opts || {};
        var note = h('div', { class: 'note', text: opts.help || '' });
        var box = h('div', { class: 'field' },
            h('label', {}, opts.step ? h('b', { class: 'step', text: opts.step }) : null, label),
            input, note);
        var error = null;
        function paint() {
            var focused = document.activeElement === input;
            box.classList.toggle('bad', !!error);
            note.classList.toggle('error', !!error);
            note.textContent = error || (focused && opts.focusHint ? opts.focusHint : (opts.help || ''));
        }
        input.addEventListener('focus', paint);
        input.addEventListener('blur', paint);
        box.setError = function (message) { error = message || null; paint(); };
        paint();
        return box;
    }

    function textInput(props) {
        var input = h('input', Object.assign({ class: 'text f', type: 'text', autocomplete: 'off', autocapitalize: 'off', spellcheck: 'false' }, props));
        return input;
    }

    root.Dingo.ui = {
        h: h, focusable: focusable, button: button, image: image, card: card,
        contentCard: contentCard, toast: toast, field: field, textInput: textInput
    };
})(window);
