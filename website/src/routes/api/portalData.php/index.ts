import { preparePortalDownload } from '~/util/portalSettings';
import { type RequestHandler } from '@qwik.dev/router';
import type { Session } from '@auth/qwik';
import { getDB } from '~/util/db';
import { listDownloads } from './catalog';

export const onGet: RequestHandler = async (requestEvent) => {
  const rawUuid = requestEvent.url.searchParams.get('all') || '';
  const session = requestEvent.sharedMap.get('session') as Session | undefined;
  const portalsList = await listDownloads(getDB(), rawUuid, session?.user?.id);

  const responseMap: Record<
    string,
    {
      file: string;
      creator: string;
      likes: number;
      block: string;
      yml: string;
    }
  > = {};

  for (const portal of portalsList) {
    const download = preparePortalDownload(portal.data);
    if (!download) continue;
    responseMap[portal.id] = {
      file: portal.portalID,
      creator: portal.creator || 'Unknown',
      likes: portal.likes,
      ...download,
    };
  }

  requestEvent.headers.set('Cache-Control', 'private, no-store');
  requestEvent.headers.set('Content-Type', 'application/json');
  requestEvent.send(200, JSON.stringify(responseMap));
};
