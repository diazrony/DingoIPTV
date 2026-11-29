// Pruebas de la lógica pura de la versión webOS: node --test webos/test
const test = require('node:test');
const assert = require('node:assert');
const util = require('../app/js/util.js');
const xtream = require('../app/js/xtream.js');
const storeLib = require('../app/js/store.js');

test('searchKey quita acentos, mayúsculas y espacios dobles', () => {
    assert.strictEqual(util.searchKey('  Película  ÁCCIÓN '), 'pelicula accion');
});

test('formatDuration entiende reloj y minutos', () => {
    assert.strictEqual(util.formatDuration('02:15:00'), '2 h 15 min');
    assert.strictEqual(util.formatDuration('45'), '45 min');
    assert.strictEqual(util.formatDuration('120'), '2 h');
    assert.strictEqual(util.formatDuration('abc'), '');
});

test('clock da formato corto y largo', () => {
    assert.strictEqual(util.clock(5 * 60000 + 9000), '5:09');
    assert.strictEqual(util.clock(3600000 + 5 * 60000 + 9000), '1:05:09');
});

test('makeAccount exige HTTPS y datos completos', () => {
    assert.throws(() => xtream.makeAccount('http://x.com', 'u', 'p'));
    assert.throws(() => xtream.makeAccount('https://x.com?a=1', 'u', 'p'));
    assert.throws(() => xtream.makeAccount('https://u:p@x.com', 'u', 'p'));
    assert.throws(() => xtream.makeAccount('https://x.com', '', 'p'));
    const a = xtream.makeAccount('https://x.com:8080/', 'u', 'p');
    assert.strictEqual(a.server, 'https://x.com:8080');
});

test('apiUrl y streamUrl codifican credenciales', () => {
    const a = xtream.makeAccount('https://x.com', 'us er', 'p&w');
    assert.strictEqual(xtream.apiUrl(a, 'get_vod_info', 'vod_id', '7'),
        'https://x.com/player_api.php?username=us%20er&password=p%26w&action=get_vod_info&vod_id=7');
    assert.strictEqual(xtream.streamUrl(a, { kind: 'live', id: '5' }), 'https://x.com/live/us%20er/p%26w/5.m3u8');
    assert.strictEqual(xtream.streamUrl(a, { kind: 'episode', id: '9', extension: 'mkv' }), 'https://x.com/series/us%20er/p%26w/9.mkv');
    assert.strictEqual(xtream.streamUrl(a, { kind: 'movie', id: '9', extension: '../x' }), 'https://x.com/movie/us%20er/p%26w/9.mp4');
});

test('parseContents descarta ids no numéricos', () => {
    const list = xtream.parseContents('movie', [
        { stream_id: 10, name: 'Uno', container_extension: 'mp4', stream_icon: 'http://i/1.png' },
        { stream_id: 'x1', name: 'Malo' },
    ]);
    assert.strictEqual(list.length, 1);
    assert.strictEqual(list[0].id, '10');
});

test('parseEpisodes acepta objeto por temporada y lista', () => {
    const series = { id: '3', title: 'Serie', cover: '' };
    const asObject = { 2: [{ id: '21', episode_num: 2 }, { id: '20', episode_num: 1 }], 1: [{ id: '11', episode_num: 1 }] };
    const r = xtream.parseEpisodes(asObject, series);
    assert.deepStrictEqual(r.map((s) => s.season), [1, 2]);
    assert.deepStrictEqual(r[1].episodes.map((e) => e.id), ['20', '21']);
    const asList = [[{ id: '5', season: 4, episode_num: 1 }]];
    assert.strictEqual(xtream.parseEpisodes(asList, series)[0].season, 4);
    assert.match(r[0].episodes[0].title, /T1 E1/);
});

test('parseDetails lee ficha y backdrop', () => {
    const d = xtream.parseDetails({ plot: 'Algo', releasedate: '2019-05-01', rating: '7.5', duration: '01:30:00', backdrop_path: ['https://b/x.jpg'] });
    assert.strictEqual(d.year, '2019');
    assert.strictEqual(d.rating, 7.5);
    assert.strictEqual(d.duration, '1 h 30 min');
    assert.strictEqual(d.backdrop, 'https://b/x.jpg');
});

const fakeSeal = async (text) => ({ iv: 'iv', data: Buffer.from(text).toString('base64') });
const fakeUnseal = async (sealed) => Buffer.from(sealed.data, 'base64').toString();

async function newStore(storage) {
    let t = 1000;
    const s = storeLib.create(storage || storeLib.memoryStorage(), () => (t += 10));
    s.ensureProfile();
    await s.saveProvider(xtream.makeAccount('https://x.com', 'u', 'p'), fakeSeal);
    return s;
}

test('Favoritos se agregan y quitan', async () => {
    const s = await newStore();
    const c = { kind: 'movie', id: '1', title: 'Peli' };
    assert.strictEqual(s.toggleSaved('favorites', c), true);
    assert.strictEqual(s.isSaved('favorites', c), true);
    assert.strictEqual(s.toggleSaved('favorites', c), false);
    assert.strictEqual(s.saved('favorites').length, 0);
});

test('Últimos vistos muestra cada Serie una sola vez, lo más reciente primero', async () => {
    const s = await newStore();
    s.saveProgress({ kind: 'episode', id: '1', seriesId: '9', title: 'a' }, 5000, false);
    s.saveProgress({ kind: 'movie', id: '2', title: 'm' }, 7000, false);
    s.saveProgress({ kind: 'episode', id: '3', seriesId: '9', title: 'b' }, 1000, false);
    const r = s.recent();
    assert.deepStrictEqual(r.map((x) => x.content.id), ['3', '2']);
});

test('Terminar un contenido reinicia la posición; un canal nunca guarda posición', async () => {
    const s = await newStore();
    const m = { kind: 'movie', id: '2', title: 'm' };
    s.saveProgress(m, 9000, true);
    assert.strictEqual(s.progressOf(m).positionMs, 0);
    assert.strictEqual(s.progressOf(m).finished, true);
    const live = { kind: 'live', id: '4', title: 'tv' };
    s.saveProgress(live, 9000, false);
    assert.strictEqual(s.progressOf(live).positionMs, 0);
});

test('Los datos se separan por Perfil', async () => {
    const s = await newStore();
    const c = { kind: 'movie', id: '1', title: 'Peli' };
    s.toggleSaved('favorites', c);
    s.addProfile('Otra persona');
    assert.strictEqual(s.saved('favorites').length, 0);
});

test('Siempre queda al menos un Perfil', async () => {
    const s = await newStore();
    s.removeProfile(s.activeProfile());
    assert.strictEqual(s.profiles().length, 1);
});

test('La contraseña nunca se guarda en claro y se recupera descifrándola', async () => {
    const storage = storeLib.memoryStorage();
    await newStore(storage);
    const raw = storage.getItem('dingo.v1');
    assert.ok(!raw.includes('"password"'));
    assert.ok(!raw.includes(Buffer.from('p').toString('utf8') + '"'));
    const again = storeLib.create(storage);
    assert.strictEqual(again.provider(), null);
    assert.strictEqual(again.hasSavedProvider(), true);
    const account = await again.unlockProvider(fakeUnseal);
    assert.strictEqual(account.password, 'p');
});

test('Sin cifrado disponible no se guarda el secreto y se pide de nuevo', async () => {
    const storage = storeLib.memoryStorage();
    const s = storeLib.create(storage);
    const sealed = await s.saveProvider(xtream.makeAccount('https://x.com', 'u', 'p'), null);
    assert.strictEqual(sealed, false);
    assert.ok(!storage.getItem('dingo.v1').includes('"p"'));
    const again = storeLib.create(storage);
    assert.strictEqual(await again.unlockProvider(fakeUnseal), null);
    assert.deepStrictEqual(again.savedProviderHint(), { server: 'https://x.com', user: 'u' });
});

test('Datos viejos con contraseña en claro se descartan', () => {
    const storage = storeLib.memoryStorage();
    storage.setItem('dingo.v1', JSON.stringify({ provider: { server: 'https://x.com', user: 'u', password: 'p' } }));
    assert.strictEqual(storeLib.create(storage).hasSavedProvider(), false);
});

const seekLib = require('../app/js/seek.js');

test('Cada toque salta 10 s y se acumulan', () => {
    const p = seekLib.planner();
    p.press(1, false, 0); p.press(1, false, 200); p.press(-1, false, 400);
    assert.strictEqual(p.pending(), 10000);
});

test('Mantener pulsado se limita y acelera poco a poco', () => {
    const p = seekLib.planner();
    p.press(1, false, 0);
    let counted = 0;
    for (let t = 10; t <= 1400; t += 10) if (p.press(1, true, t)) counted++;
    assert.strictEqual(counted, 4);
    assert.strictEqual(p.pending(), 50000);
    assert.strictEqual(seekLib.stepFor(1500), 30000);
    assert.strictEqual(seekLib.stepFor(4000), 60000);
});

test('commit aplica una sola vez y respeta los límites del video', () => {
    const p = seekLib.planner();
    p.press(-1, false, 0);
    assert.strictEqual(p.commit(5000, 100000), 0);
    assert.strictEqual(p.commit(5000, 100000), null);
    p.press(1, false, 0);
    assert.strictEqual(p.commit(98000, 100000), 99000);
});

test('Atrás oculta los controles antes de salir', () => {
    assert.strictEqual(seekLib.backAction(true, false), 'hide');
    assert.strictEqual(seekLib.backAction(false, true), 'hide');
    assert.strictEqual(seekLib.backAction(false, false), 'exit');
});

test('El formulario de conexión dice qué campo corregir', () => {
    assert.strictEqual(xtream.normalizeServer('  tv.example.com:8443 '), 'https://tv.example.com:8443');
    assert.strictEqual(xtream.normalizeServer('https://'), '');
    assert.strictEqual(xtream.checkConnect('tv.example.com', 'ana', 'x').any, false);
    const empty = xtream.checkConnect('', '', '');
    assert.ok(empty.server && empty.user && empty.password);
    assert.match(xtream.checkConnect('http://tv.example.com', 'a', 'b').server, /https:\/\//);
    assert.ok(xtream.checkConnect('tv.example.com?x=1', 'a', 'b').server);
});

test('Nombres de perfil: limpieza, requeridos y duplicados', () => {
    assert.strictEqual(util.cleanProfileName('  Ana   María '), 'Ana María');
    assert.strictEqual(util.cleanProfileName('x'.repeat(80)).length, util.MAX_PROFILE_NAME);
    assert.ok(util.checkProfileName('   ', []));
    assert.ok(util.checkProfileName('ana', ['Ana', 'Luis']));
    assert.strictEqual(util.checkProfileName('Ana', ['Luis']), null);
});

test('Avatar estable por nombre', () => {
    assert.strictEqual(util.profileInitial(' ana'), 'A');
    assert.strictEqual(util.profileInitial('  '), '?');
    assert.strictEqual(util.profileColorIndex('Ana', 5), util.profileColorIndex('ana', 5));
});

test('Cambiar el nombre de un perfil conserva sus datos', async () => {
    const s = await newStore();
    const id = s.activeProfile();
    const c = { kind: 'movie', id: '1', title: 'Peli' };
    s.toggleSaved('favorites', c);
    s.renameProfile(id, '  Rony  ');
    assert.strictEqual(s.activeProfileName(), 'Rony');
    assert.strictEqual(s.saved('favorites').length, 1);
});

test('Cerrar sesión olvida al proveedor pero conserva los perfiles', async () => {
    const s = await newStore();
    s.clearProvider();
    assert.strictEqual(s.provider(), null);
    assert.strictEqual(s.hasSavedProvider(), false);
    assert.strictEqual(s.profiles().length, 1);
});
