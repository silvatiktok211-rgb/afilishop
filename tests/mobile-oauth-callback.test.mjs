import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { test } from 'node:test';
import { runInNewContext } from 'node:vm';

const html = readFileSync(new URL('../public/mobile-oauth-callback.html', import.meta.url), 'utf8');
const script = html.match(/<script>([\s\S]*?)<\/script>/)[1];
const state = 'AfiliShopState_0123456789abcdef0123456789';

function openCallback({ packageName = 'com.afilishop.app.debug', oauthState = state,
  hash = '#access_token=test-access&refresh_token=test-refresh', android = true } = {}) {
  const events = {};
  const timers = new Map();
  const redirects = [];
  const history = [];
  const status = { textContent: '' };
  const button = { hidden: true, addEventListener: (name, fn) => { events[name] = fn; } };
  const document = {
    hidden: false, title: 'Entrando na AfiliShop',
    getElementById: id => id === 'status' ? status : button,
    addEventListener: (name, fn) => { events[name] = fn; },
  };
  const window = {
    location: {
      search: '?' + new URLSearchParams({ oauth_state: oauthState, app_package: packageName }),
      hash, replace: url => redirects.push(url),
    },
    history: { replaceState: (...args) => history.push(args) },
    setTimeout: fn => { timers.set(1, fn); return 1; },
    clearTimeout: id => timers.delete(id),
    addEventListener: (name, fn) => { events[name] = fn; },
  };
  runInNewContext(script, { window, document, navigator: { userAgent: android ? 'Android' : 'Desktop' }, URLSearchParams });
  return { document, events, timers, redirects, history, status, button };
}

test('valid Google session returns immediately for preview and release packages', () => {
  for (const packageName of ['com.afilishop.app', 'com.afilishop.app.debug']) {
    const result = openCallback({ packageName });
    assert.equal(result.redirects.length, 1);
    const url = new URL(result.redirects[0]);
    assert.equal(url.protocol, 'afilishop:');
    assert.equal(url.hostname, 'oauth-callback');
    assert.equal(url.searchParams.get('access_token'), 'test-access');
    assert.equal(url.searchParams.get('refresh_token'), 'test-refresh');
    assert.equal(url.searchParams.get('oauth_state'), state);
    assert.equal(url.searchParams.get('app_package'), packageName);
    assert.equal(result.history[0][2], '/mobile-oauth-callback.html');
    assert.equal(result.button.hidden, false);
    assert.match(result.status.textContent, /Voltando/);
  }
});

test('opening the app cancels fallback so the session is not delivered twice', () => {
  for (const event of ['visibilitychange', 'pagehide', 'click']) {
    const result = openCallback();
    result.document.hidden = true;
    result.events[event]();
    assert.equal(result.timers.size, 0);
    assert.equal(result.redirects.length, 1);
  }
});

test('older browsers get an explicit package fallback while the page is visible', () => {
  const result = openCallback();
  result.timers.get(1)();
  assert.equal(result.redirects.length, 2);
  assert.match(result.redirects[1], /^intent:\/\/oauth-callback\?/);
  assert.match(result.redirects[1], /;package=com\.afilishop\.app\.debug;end$/);
});

test('invalid state or package cannot open the app', () => {
  for (const input of [{ oauthState: 'short' }, { packageName: 'com.other.app' }]) {
    const result = openCallback(input);
    assert.equal(result.redirects.length, 0);
    assert.equal(result.button.hidden, true);
    assert.equal(result.timers.size, 0);
  }
});

test('missing session and provider errors return an error rather than login success', () => {
  for (const hash of ['', '#error=access_denied&error_description=Cancelled']) {
    const result = openCallback({ hash });
    const params = new URL(result.redirects[0]).searchParams;
    assert.ok(params.get('error'));
    assert.equal(params.has('access_token'), false);
    assert.match(result.status.textContent, /Não foi possível/);
  }
});

test('non-Android browser offers a manual return without automatic redirects', () => {
  const result = openCallback({ android: false });
  assert.equal(result.redirects.length, 0);
  assert.equal(result.timers.size, 0);
  assert.match(result.button.href, /^afilishop:\/\//);
});
