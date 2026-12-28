import { expect, test, vi } from 'vite-plus/test';
import { discordLink } from './discord';

const config = {
  clientId: 'local',
  clientSecret: 'test',
  redirectUri: 'https://example.test/linkDiscord/',
};
const user = {
  username: 'Test',
  id: '123456789012345678',
  discriminator: '1234',
};
const token = { access_token: 'fixture' };

test('one time limit covers the exchange and user lookup', async () => {
  const request = vi
    .fn<(url: string, init: RequestInit) => Promise<Response>>()
    .mockResolvedValueOnce(Response.json(token))
    .mockResolvedValueOnce(Response.json(user));
  expect(await discordLink('code', config, request)).toBe(
    'Test#1234 (123456789012345678)'
  );
  const [[, exchange], [, lookup]] = request.mock.calls;
  expect(exchange.signal).toBeInstanceOf(AbortSignal);
  expect(lookup.signal).toBe(exchange.signal);
  expect(lookup.headers).toEqual({ Authorization: 'Bearer fixture' });
});

test('missing configuration and failed exchanges do not start a profile lookup', async () => {
  const request = vi.fn<() => Promise<Response>>();
  for (const key of Object.keys(config)) {
    expect(
      await discordLink('code', { ...config, [key]: '' }, request)
    ).toBeNull();
  }
  expect(request).not.toHaveBeenCalled();
  request
    .mockRejectedValueOnce(new Error('offline'))
    .mockResolvedValueOnce(Response.json(token, { status: 400 }))
    .mockResolvedValueOnce(Response.json({}))
    .mockResolvedValueOnce(new Response('not JSON'));
  for (let i = 0; i < 4; i++)
    expect(await discordLink('code', config, request)).toBeNull();
  expect(request).toHaveBeenCalledTimes(4);
});

test('only valid Discord identities can be stored', async () => {
  for (const result of [
    Response.json(user, { status: 401 }),
    Response.json({}),
    Response.json({ ...user, id: 'bad' }),
    Response.json({ ...user, username: '' }),
  ]) {
    const request = vi
      .fn<() => Promise<Response>>()
      .mockResolvedValueOnce(Response.json(token))
      .mockResolvedValueOnce(result);
    expect(await discordLink('code', config, request)).toBeNull();
  }
});
