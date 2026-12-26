'use strict';
/* Unit tests for the browser beacon script. Run with: node tests/test_analytics.js */
const assert = require('assert');
const fs = require('fs');
const path = require('path');
const vm = require('vm');

const CODE = fs.readFileSync(path.resolve(__dirname, '..', 'analytics.js'), 'utf8');

class FakeBlob {
  constructor(parts) {
    this.text = parts.join('');
  }
}

function makeEnv(options) {
  options = options || {};
  const sent = [];
  const listeners = {};
  const fetchCalls = [];
  let now = options.now || 1000;
  const location = {
    hostname: options.hostname || 'opub.cn',
    pathname: options.pathname || '/',
    href: options.href || 'https://opub.cn' + (options.pathname || '/')
  };
  const document = {
    visibilityState: options.visibilityState || 'visible',
    addEventListener(type, fn) {
      (listeners[type] = listeners[type] || []).push(fn);
    },
    removeEventListener(type, fn) {
      listeners[type] = (listeners[type] || []).filter(x => x !== fn);
    }
  };
  const navigator = {};
  if (!options.noBeacon) {
    navigator.sendBeacon = (url, blob) => {
      sent.push({url, payload: JSON.parse(blob.text)});
      return true;
    };
  }
  const context = {
    location,
    document,
    navigator,
    Blob: FakeBlob,
    URL,
    Date: {now: () => now},
    fetch: (url, init) => {
      fetchCalls.push({url, init});
      return {catch() { return this; }};
    }
  };
  vm.createContext(context);
  vm.runInContext(CODE, context);
  function fire(type, event) {
    (listeners[type] || []).forEach(fn => fn(event));
  }
  return {
    sent, fetchCalls, listeners, location, document, fire,
    setVisibility(value) {
      document.visibilityState = value;
      fire('visibilitychange', {});
    },
    setNow(value) { now = value; }
  };
}

let passed = 0;
function test(name, fn) {
  fn();
  passed += 1;
  console.log('ok', passed, '-', name);
}

test('home sends exactly one pageview', () => {
  const env = makeEnv({pathname: '/'});
  assert.deepStrictEqual(env.sent, [{url: '/opub-analytics/collect', payload: {type: 'pageview', page: 'home'}}]);
  assert.strictEqual(env.fetchCalls.length, 0);
});

test('autoclick, guide, privacy and index paths map to the right pages', () => {
  const cases = {
    '/autoclick/': 'autoclick',
    '/autoclick/index.html': 'autoclick',
    '/autoclick/guide/': 'autoclick_guide',
    '/autoclick/guide/index.html': 'autoclick_guide',
    '/autoclick/privacy/': 'autoclick_privacy'
  };
  Object.keys(cases).forEach(pathname => {
    const env = makeEnv({pathname});
    assert.deepStrictEqual(env.sent[0].payload, {type: 'pageview', page: cases[pathname]});
  });
});

test('other hosts and unknown paths do nothing', () => {
  assert.strictEqual(makeEnv({hostname: 'dachitech.xyz', pathname: '/'}).sent.length, 0);
  assert.strictEqual(makeEnv({hostname: 'example.com', pathname: '/autoclick/'}).sent.length, 0);
  assert.strictEqual(makeEnv({pathname: '/autoclick/downloads/'}).sent.length, 0);
  assert.strictEqual(makeEnv({pathname: '/no-such-page/'}).sent.length, 0);
});

test('hidden tabs wait for visibility and only report once', () => {
  const env = makeEnv({pathname: '/autoclick/', visibilityState: 'hidden'});
  assert.strictEqual(env.sent.length, 0);
  env.setVisibility('visible');
  assert.strictEqual(env.sent.length, 1);
  env.setVisibility('visible');
  assert.strictEqual(env.sent.length, 1);
  assert.strictEqual(env.listeners.visibilitychange.length, 0);
});

test('download click on a nested APK link is tracked with the current page', () => {
  const env = makeEnv({pathname: '/autoclick/'});
  const anchor = {tagName: 'A', href: 'https://opub.cn/autoclick/downloads/AutoClick-1.0.2-beta-offline.apk', parentElement: env.document};
  const target = {tagName: 'SPAN', parentElement: anchor};
  env.fire('click', {target, defaultPrevented: false});
  assert.strictEqual(env.sent.length, 2);
  assert.deepStrictEqual(env.sent[1].payload, {
    type: 'download', page: 'autoclick', file: 'AutoClick-1.0.2-beta-offline.apk'
  });
});

test('ZIP, uppercase extension and guide-page clicks are tracked', () => {
  const env = makeEnv({pathname: '/autoclick/guide/'});
  const anchor = {tagName: 'A', href: 'https://www.opub.cn/autoclick/downloads/AutoClick-1.0.2-beta.zip', parentElement: env.document};
  env.fire('click', {target: anchor, defaultPrevented: false});
  assert.strictEqual(env.sent[1].payload.type, 'download');
  assert.strictEqual(env.sent[1].payload.page, 'autoclick_guide');
  assert.strictEqual(env.sent[1].payload.file, 'AutoClick-1.0.2-beta.zip');
});

test('non-product, external and checksum links are ignored', () => {
  const env = makeEnv({pathname: '/autoclick/'});
  for (const href of [
    'https://opub.cn/autoclick/downloads/SHA256SUMS',
    'https://opub.cn/autoclick/downloads/AutoClick-1.0.2-beta-SHA256SUMS.txt',
    'https://example.com/autoclick/downloads/AutoClick.apk',
    'https://opub.cn/autoclick/guide/',
    'https://opub.cn/autoclick/downloads/../evil.apk'
  ]) {
    const anchor = {tagName: 'A', href, parentElement: env.document};
    env.fire('click', {target: anchor, defaultPrevented: false});
  }
  assert.strictEqual(env.sent.length, 1);
});

test('double clicks within 1.5s are debounced and later clicks count again', () => {
  const env = makeEnv({pathname: '/autoclick/', now: 10000});
  const anchor = {tagName: 'A', href: 'https://opub.cn/autoclick/downloads/AutoClick-1.0.2-beta.zip', parentElement: env.document};
  env.fire('click', {target: anchor, defaultPrevented: false});
  env.setNow(10500);
  env.fire('click', {target: anchor, defaultPrevented: false});
  assert.strictEqual(env.sent.length, 2);
  env.setNow(12000);
  env.fire('click', {target: anchor, defaultPrevented: false});
  assert.strictEqual(env.sent.length, 3);
});

test('prevented clicks and plain-text targets do nothing', () => {
  const env = makeEnv({pathname: '/autoclick/'});
  const anchor = {tagName: 'A', href: 'https://opub.cn/autoclick/downloads/AutoClick-1.0.2-beta.zip', parentElement: env.document};
  env.fire('click', {target: anchor, defaultPrevented: true});
  env.fire('click', {target: {tagName: 'DIV', parentElement: env.document}, defaultPrevented: false});
  assert.strictEqual(env.sent.length, 1);
});

test('home and other content pages do not attach download listeners', () => {
  assert.strictEqual(makeEnv({pathname: '/'}).listeners.click, undefined);
  assert.ok(makeEnv({pathname: '/autoclick/'}).listeners.click.length === 1);
});

test('falls back to keepalive fetch when sendBeacon is unavailable', () => {
  const env = makeEnv({pathname: '/', noBeacon: true});
  assert.strictEqual(env.fetchCalls.length, 1);
  assert.strictEqual(env.fetchCalls[0].url, '/opub-analytics/collect');
  assert.strictEqual(env.fetchCalls[0].init.method, 'POST');
  assert.strictEqual(env.fetchCalls[0].init.keepalive, true);
  assert.strictEqual(env.fetchCalls[0].init.credentials, 'omit');
  assert.strictEqual(JSON.parse(env.fetchCalls[0].init.body).type, 'pageview');
});

console.log('\n' + passed + ' tracker tests passed');
