'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

const site = path.join(__dirname, '..', 'docs');
const manifest = JSON.parse(fs.readFileSync(path.join(site, 'manifest.webmanifest'), 'utf8'));

function pngDimensions(file) {
  const bytes = fs.readFileSync(file);
  assert.deepEqual(bytes.subarray(0, 8), Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]));
  return { width: bytes.readUInt32BE(16), height: bytes.readUInt32BE(20) };
}

test('PWA manifest declares a scoped, standalone Turkish app with install icons', () => {
  assert.equal(manifest.lang, 'tr-TR');
  assert.equal(manifest.display, 'standalone');
  assert.equal(manifest.start_url, './');
  assert.equal(manifest.scope, './');
  assert.ok(manifest.icons.some((icon) => icon.sizes === '192x192' && icon.purpose === 'any'));
  assert.ok(manifest.icons.some((icon) => icon.sizes === '512x512' && icon.purpose.includes('maskable')));
});

test('PWA icon files match the manifest dimensions and the iOS touch icon size', () => {
  assert.deepEqual(pngDimensions(path.join(site, 'assets', 'pwa-icon-192.png')), { width: 192, height: 192 });
  assert.deepEqual(pngDimensions(path.join(site, 'assets', 'pwa-icon-512.png')), { width: 512, height: 512 });
  assert.deepEqual(pngDimensions(path.join(site, 'assets', 'apple-touch-icon.png')), { width: 180, height: 180 });
});

test('material textures are optimized JPEGs shared by web and Android', () => {
  const textureNames = [
    'nutrition-crystal-texture.jpg',
    'nutrition-grain-texture.jpg',
    'nutrition-liquid-texture.jpg',
    'nutrition-sparkling-texture.jpg',
    'nutrition-cola-texture.jpg'
  ];
  textureNames.forEach((name) => {
    const webBytes = fs.readFileSync(path.join(site, 'assets', name));
    const androidName = name.replaceAll('-', '_');
    const androidBytes = fs.readFileSync(path.join(__dirname, '..', 'app', 'src', 'main', 'res', 'drawable-nodpi', androidName));
    assert.deepEqual(webBytes.subarray(0, 2), Buffer.from([0xff, 0xd8]));
    assert.ok(webBytes.length < 128 * 1024, `${name} should remain lightweight`);
    assert.deepEqual(androidBytes, webBytes, `${name} should match Android's packaged texture`);
  });
});

test('mobile HTML links the manifest, service worker script and Apple web-app metadata', () => {
  const html = fs.readFileSync(path.join(site, 'index.html'), 'utf8');
  const pwaScript = fs.readFileSync(path.join(site, 'pwa.js'), 'utf8');
  const worker = fs.readFileSync(path.join(site, 'sw.js'), 'utf8');
  assert.match(html, /viewport[^>]+viewport-fit=cover/);
  assert.match(html, /rel="manifest" href="\.\/manifest\.webmanifest"/);
  assert.match(html, /apple-mobile-web-app-capable" content="yes"/);
  assert.match(html, /href="\.\/styles\.css\?v=14"/);
  assert.match(html, /src="\.\/core\.js\?v=14"/);
  assert.match(html, /src="\.\/app\.js\?v=14"/);
  assert.match(pwaScript, /serviceWorker\.register\('\.\/sw\.js'\)/);
  assert.match(worker, /gidanaliz-shell-v14/);
  assert.match(worker, /'styles\.css\?v=14'/);
  assert.match(worker, /'core\.js\?v=14'/);
  assert.match(worker, /'app\.js\?v=14'/);
  assert.doesNotMatch(worker, /ingredient_jar_overlay/);
  assert.match(worker, /client\.navigate\(client\.url\)/);
  assert.match(worker, /assets\/nutrition-crystal-texture\.jpg/);
  assert.match(worker, /assets\/nutrition-grain-texture\.jpg/);
  assert.match(worker, /assets\/nutrition-liquid-texture\.jpg/);
  assert.match(worker, /assets\/nutrition-sparkling-texture\.jpg/);
  assert.match(worker, /assets\/nutrition-cola-texture\.jpg/);
  assert.match(worker, /request\.mode === 'navigate'/);
  assert.match(worker, /url\.origin !== BASE_URL\.origin/);
});
