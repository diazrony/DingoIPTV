// Servicio JS de webOS (Node). Se escribe en ES5 porque las TV antiguas traen un Node muy viejo.
// Solo hace GET de texto por HTTPS a la API del proveedor; la app lo usa si el navegador de la TV
// bloquea la petición directa por CORS.
var Service = require('webos-service');
var https = require('https');
var http = require('http');
var urlParser = require('url');

var service = new Service('com.dingoiptv.tv.service');
var MAX_BYTES = 25 * 1000 * 1000;
var MAX_REDIRECTS = 3;

function get(rawUrl, redirects, done) {
    var target;
    try {
        target = urlParser.parse(rawUrl);
    } catch (e) {
        return done({ error: 'Dirección no válida.' });
    }
    // El puente solo habla con la API por HTTPS; el video nunca pasa por aquí.
    if (target.protocol !== 'https:' || !target.hostname || target.auth) {
        return done({ error: 'Solo se admite HTTPS.' });
    }
    var finished = false;
    function finish(result) {
        if (finished) return;
        finished = true;
        done(result);
    }
    var req = https.get({
        hostname: target.hostname,
        port: target.port || 443,
        path: target.path,
        headers: { 'User-Agent': 'DingoIPTV-webOS', 'Accept': 'application/json,*/*' }
    }, function (res) {
        if (res.statusCode >= 300 && res.statusCode < 400 && res.headers.location) {
            res.resume();
            if (redirects <= 0) return finish({ error: 'Demasiadas redirecciones.' });
            return get(urlParser.resolve(rawUrl, res.headers.location), redirects - 1, finish);
        }
        var size = 0;
        var chunks = [];
        res.setEncoding('utf8');
        res.on('data', function (chunk) {
            size += chunk.length;
            if (size > MAX_BYTES) {
                req.abort();
                return finish({ error: 'La respuesta es demasiado grande.' });
            }
            chunks.push(chunk);
        });
        res.on('end', function () {
            finish({ status: res.statusCode, body: res.statusCode === 200 ? chunks.join('') : '' });
        });
        res.on('error', function () { finish({ error: 'Se cortó la conexión.' }); });
    });
    req.setTimeout(20000, function () {
        req.abort();
        finish({ error: 'El proveedor tardó demasiado en responder.' });
    });
    req.on('error', function () { finish({ error: 'No se pudo conectar con el proveedor.' }); });
}

service.register('fetch', function (message) {
    var url = message.payload && message.payload.url;
    if (typeof url !== 'string') {
        return message.respond({ returnValue: false, errorText: 'Falta la dirección.' });
    }
    get(url, MAX_REDIRECTS, function (result) {
        if (result.error) {
            message.respond({ returnValue: false, errorText: result.error });
        } else {
            message.respond({ returnValue: true, status: result.status, body: result.body });
        }
    });
});
