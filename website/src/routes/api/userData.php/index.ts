import { type RequestHandler } from '@qwik.dev/router';
import { getDB } from '~/util/db';
import { preferencesForPlayer } from '~/util/cosmetics';

export const onGet: RequestHandler = async (requestEvent) => {
  const uuid = requestEvent.url.searchParams.get('ingameCosmetics') || '';
  requestEvent.json(200, await preferencesForPlayer(getDB(), uuid));
};
