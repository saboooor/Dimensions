import { expect, test } from 'vite-plus/test';
import { linkNotice } from './linkNotice';

test('return messages reflect the current account state and never echo query text', () => {
  const empty = {
    discordAccount: '',
    minecraftAccount: '',
    paypalVerified: false,
  };
  const linked = {
    discordAccount: 'Discord',
    minecraftAccount: 'mc',
    paypalVerified: true,
  };
  for (const success of [
    'discord_linked',
    'minecraft_linked',
    'paypal_linked',
  ]) {
    const params = new URLSearchParams({ success });
    expect(linkNotice(params, linked)?.success).toBe(true);
    expect(linkNotice(params, empty)).toBeNull();
  }
  const unlink = new URLSearchParams({ success: 'minecraft_unlinked' });
  expect(linkNotice(unlink, linked)).toBeNull();
  expect(linkNotice(unlink, empty)?.success).toBe(true);
  expect(
    linkNotice(new URLSearchParams('error=discord_link_failed'), empty)?.success
  ).toBe(false);
  expect(linkNotice(new URLSearchParams('error=arbitrary'), empty)).toBeNull();
});
