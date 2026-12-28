import { expect, test } from 'vite-plus/test';
import { destination } from './destination';

test('sign-in can resume only the original protected screens', () => {
  expect(destination('points').href).toBe('/points/');
  expect(destination('minecraft').href).toBe('/linkMinecraft/');
  expect(destination('unlink').href).toBe('/linkMinecraft/?unlink=true');
  expect(destination('paypal').href).toBe('/linkPaypal/');
  for (const other of [
    null,
    'profile',
    'https://example.test/',
    '//example.test/',
    'constructor',
    '/linkDiscord/?code=private',
  ]) {
    expect(destination(other).href).toBe('/profile/');
  }
});
