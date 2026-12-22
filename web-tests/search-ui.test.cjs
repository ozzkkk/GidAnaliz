'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const core = require('../docs/core.js');

const site = path.join(__dirname, '..', 'docs');

class FakeClassList {
  constructor() {
    this.tokens = new Set();
  }

  add(token) { this.tokens.add(token); }
  remove(token) { this.tokens.delete(token); }
  contains(token) { return this.tokens.has(token); }

  toggle(token, force) {
    const shouldAdd = force === undefined ? !this.tokens.has(token) : Boolean(force);
    if (shouldAdd) this.tokens.add(token);
    else this.tokens.delete(token);
    return shouldAdd;
  }
}

class FakeElement {
  constructor(id) {
    this.id = id;
    this.classList = new FakeClassList();
    this.dataset = {};
    this.listeners = new Map();
    this.textContent = '';
    this.value = '';
    this.disabled = false;
    this.children = [];
  }

  addEventListener(type, listener) {
    const listeners = this.listeners.get(type) || [];
    listeners.push(listener);
    this.listeners.set(type, listeners);
  }

  removeAttribute(name) { this[name] = ''; }
  replaceChildren(...children) { this.children = children; }
  focus() {}
}

class FakeImage {
  addEventListener() {}
  set src(value) { this._src = value; }
  get src() { return this._src; }
}

function createHarness(fetch) {
  const html = fs.readFileSync(path.join(site, 'index.html'), 'utf8');
  const ids = [...html.matchAll(/\bid="([^"]+)"/g)].map((match) => match[1]);
  const elements = new Map(ids.map((id) => [id, new FakeElement(id)]));
  const document = {
    baseURI: 'https://example.test/GidAnaliz/',
    getElementById(id) { return elements.get(id) || null; },
    querySelector() { return null; }
  };
  const window = {
    GidAnalizCore: core,
    location: { pathname: '/GidAnaliz/' },
    setTimeout,
    clearTimeout
  };
  const localStorage = {
    getItem() { return null; },
    setItem() {}
  };
  const context = vm.createContext({
    window,
    document,
    navigator: {},
    localStorage,
    fetch,
    Image: FakeImage,
    URL,
    AbortController,
    setTimeout,
    clearTimeout
  });
  vm.runInContext(fs.readFileSync(path.join(site, 'app.js'), 'utf8'), context, {
    filename: 'docs/app.js'
  });
  return { elements, document };
}

test('barcode search form submits a valid barcode to Open Food Facts and restores the button', async () => {
  const requests = [];
  const { elements } = createHarness(async (url, options) => {
    requests.push({ url: String(url), options });
    return { status: 404, ok: false };
  });
  const form = elements.get('lookup-form');
  const input = elements.get('barcode-input');
  const button = elements.get('search-button');
  let prevented = false;
  input.value = '8690504135913';

  for (const listener of form.listeners.get('submit') || []) {
    listener({ preventDefault() { prevented = true; } });
  }
  await new Promise((resolve) => setTimeout(resolve, 0));

  assert.equal(prevented, true);
  assert.equal(requests.length, 1);
  assert.match(requests[0].url, /world\.openfoodfacts\.org\/api\/v3\/product\/8690504135913/);
  assert.equal(button.disabled, false);
  assert.equal(button.textContent, 'Ürünü ara');
  assert.equal(elements.get('not-found-card').classList.contains('is-hidden'), false);
});

test('barcode search rejects invalid input with visible guidance and no network request', () => {
  let requestCount = 0;
  const { elements } = createHarness(async () => {
    requestCount += 1;
    return { status: 404, ok: false };
  });
  const form = elements.get('lookup-form');
  elements.get('barcode-input').value = '12345';

  for (const listener of form.listeners.get('submit') || []) {
    listener({ preventDefault() {} });
  }

  assert.equal(requestCount, 0);
  assert.equal(elements.get('status-message').textContent, 'Geçerli barkod olarak 8–14 rakam gir.');
  assert.equal(elements.get('status-message').classList.contains('is-hidden'), false);
});
