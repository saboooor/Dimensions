import { z } from '@qwik.dev/router';

type Credentials = {
  clientId?: string;
  clientSecret?: string;
  redirectUri?: string;
};

const token = z.object({ access_token: z.string().trim().min(1) });
const identity = z.object({
  id: z.string().regex(/^[0-9]+$/),
  username: z.string().trim().min(1),
  discriminator: z
    .string()
    .regex(/^[0-9]+$/)
    .optional(),
});

export async function discordLink(
  code: string,
  { clientId, clientSecret, redirectUri }: Credentials,
  request: (url: string, init: RequestInit) => Promise<Response> = fetch
) {
  if (
    !code.trim() ||
    !clientId?.trim() ||
    !clientSecret?.trim() ||
    !redirectUri?.trim()
  )
    return null;

  try {
    const signal = AbortSignal.timeout(10000);
    const exchange = await request('https://discord.com/api/oauth2/token', {
      method: 'POST',
      headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
      body: new URLSearchParams({
        client_id: clientId,
        client_secret: clientSecret,
        grant_type: 'authorization_code',
        code,
        redirect_uri: redirectUri,
      }),
      signal,
    });
    if (!exchange.ok) return null;
    const credentials = token.safeParse(await exchange.json());
    if (!credentials.success) return null;
    const response = await request('https://discord.com/api/users/@me', {
      headers: { Authorization: `Bearer ${credentials.data.access_token}` },
      signal,
    });
    if (!response.ok) return null;
    const profile = identity.safeParse(await response.json());
    if (!profile.success) return null;
    const { username, discriminator, id } = profile.data;
    return `${username}#${discriminator || '0'} (${id})`;
  } catch {
    return null;
  }
}
