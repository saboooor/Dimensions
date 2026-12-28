import { expect, test } from 'vite-plus/test';
import { avatarError, avatarLimit, avatarSizeError } from './avatar';

const png = '\x89PNG\r\n\x1a\n\0\0\0\rIHDR';

test('avatar types must match the uploaded file signature', () => {
  for (const [mime, header] of [
    ['png', png],
    ['jpeg', '\xff\xd8\xff\xe0'],
    ['gif', 'GIF89a'],
    ['gif', 'GIF87a'],
    ['webp', 'RIFF....WEBPVP8L'],
  ]) {
    const payload = btoa(header.padEnd(32, '\0'));
    expect(avatarError(`data:image/${mime};base64,${payload}`)).toBeNull();
    const wrong = mime === 'gif' ? 'png' : 'gif';
    expect(avatarError(`data:image/${wrong};base64,${payload}`)).toBeTruthy();
  }
});

test('empty, malformed and unsupported uploads cannot replace an avatar', () => {
  for (const data of [
    '',
    'data:image/png;base64,',
    'data:image/png;base64,abc!',
    'data:image/png;base64,YWJj',
    'data:image/svg+xml;base64,PHN2Zz48L3N2Zz4=',
    'data:image/png,xxx',
    'https://example.com/avatar.png',
  ]) {
    expect(avatarError(data)).toBeTruthy();
  }
});

test('the avatar limit applies to decoded bytes, including the final group', () => {
  const image = (size: number) =>
    'data:image/png;base64,' + btoa(png.padEnd(size, '\0'));
  expect(avatarError(image(avatarLimit))).toBeNull();
  expect(avatarError(image(avatarLimit + 1))).toBe(avatarSizeError);
  expect(avatarError(image(avatarLimit * 2))).toBe(avatarSizeError);
});
