// Cómo se salta en el reproductor, al estilo de las apps de streaming grandes (igual que en Android):
// cada toque de ← o → salta 10 s, y mantener la tecla acelera poco a poco (10 s, 30 s, 60 s). Los saltos
// se suman y se aplican juntos cuando la persona deja de pulsar.
(function (root) {
    'use strict';

    var STEP_MS = 10000;
    var REPEAT_GAP_MS = 350;
    var COMMIT_DELAY_MS = 600;

    function stepFor(heldMs) {
        if (heldMs < 1500) return 10000;
        if (heldMs < 4000) return 30000;
        return 60000;
    }

    /** Destino dentro del video: nunca antes del inicio ni pasado el final. */
    function target(positionMs, deltaMs, durationMs) {
        var last = durationMs > 0 ? Math.max(0, durationMs - 1000) : Infinity;
        return Math.min(last, Math.max(0, positionMs + deltaMs));
    }

    function planner() {
        var pending = 0, heldSince = 0, lastStepAt = 0;
        return {
            pending: function () { return pending; },
            /** direction: -1 o 1; isRepeat: la tecla se mantiene pulsada. Devuelve true si sumó un salto. */
            press: function (direction, isRepeat, nowMs) {
                if (!isRepeat) {
                    heldSince = nowMs; lastStepAt = nowMs;
                    pending += direction * STEP_MS;
                    return true;
                }
                // Mantener pulsado repite la tecla decenas de veces por segundo: se limita el ritmo.
                if (nowMs - lastStepAt < REPEAT_GAP_MS) return false;
                lastStepAt = nowMs;
                pending += direction * stepFor(nowMs - heldSince);
                return true;
            },
            preview: function (positionMs, durationMs) { return target(positionMs, pending, durationMs); },
            /** Posición a la que ir con lo acumulado, o null si no hay nada pendiente. */
            commit: function (positionMs, durationMs) {
                if (pending === 0) return null;
                var t = target(positionMs, pending, durationMs);
                pending = 0;
                return t;
            },
            cancel: function () { pending = 0; }
        };
    }

    /** «Atrás»: primero oculta los controles y, si ya están ocultos, sale del video. */
    function backAction(controlsVisible, seeking) {
        return controlsVisible || seeking ? 'hide' : 'exit';
    }

    var api = { planner: planner, stepFor: stepFor, target: target, backAction: backAction, STEP_MS: STEP_MS, REPEAT_GAP_MS: REPEAT_GAP_MS, COMMIT_DELAY_MS: COMMIT_DELAY_MS };
    if (typeof module !== 'undefined' && module.exports) module.exports = api;
    else { root.Dingo = root.Dingo || {}; root.Dingo.seek = api; }
})(typeof window !== 'undefined' ? window : this);
