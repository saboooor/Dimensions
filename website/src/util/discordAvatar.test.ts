import { expect, test } from 'vite-plus/test';
import { discordAvatar } from './discordAvatar';

const id = '8388608';

test('Discord images support static, animated, default and legacy avatars', () => {
  const cdn = 'https://cdn.discordapp.com';
  expect(discordAvatar({ id, avatar: 'abc123' })).toBe(
    `${cdn}/avatars/${id}/abc123.png`
  );
  expect(discordAvatar({ id, avatar: 'a_abc123' })).toBe(
    `${cdn}/avatars/${id}/a_abc123.gif`
  );
  expect(discordAvatar({ id, avatar: null, discriminator: '0' })).toBe(
    `${cdn}/embed/avatars/2.png`
  );
  expect(discordAvatar({ id, avatar: null, discriminator: '0013' })).toBe(
    `${cdn}/embed/avatars/3.png`
  );
});

test('incomplete Discord responses cannot create broken image URLs', () => {
  expect(discordAvatar({ id: 'bad', discriminator: '0' })).toBeNull();
  expect(discordAvatar({ id, discriminator: 'abc' })).toBeNull();
  expect(discordAvatar({ id, avatar: '../bad' })).toBeNull();
  expect(discordAvatar({})).toBeNull();
});
