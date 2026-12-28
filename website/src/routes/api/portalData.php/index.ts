import { preparePortalDownload } from '~/util/portalSettings';
import { parsePortalId } from '~/util/portalId';
import { type RequestHandler } from '@qwik.dev/router';
import type { Session } from '@auth/qwik';
import { getDB } from '~/util/db';
import { listDownloads, listSummaries } from './catalog';

export const onGet: RequestHandler = async (requestEvent) => {
  const params = requestEvent.url.searchParams;
  const rawUuid = params.get('all') || '';
  const session = requestEvent.sharedMap.get('session') as Session | undefined;
  const viewerId = session?.user?.id;
  requestEvent.headers.set('Cache-Control', 'private, no-store');

  // Older plugins expect every entry to include YAML when neither option is set.
  const selected = parsePortalId(params.get('download'));
  if (selected === null) {
    requestEvent.json(400, {});
    return;
  }
  const db = getDB();
  const rows =
    !selected && params.get('summary') === '1'
      ? await listSummaries(db, rawUuid, viewerId)
      : await listDownloads(db, rawUuid, viewerId, selected || undefined);
  const responseMap: Record<
    string,
    {
      file: string;
      creator: string;
      likes: number;
      block: string;
      yml?: string;
    }
  > = {};

  for (const portal of rows) {
    const download =
      'data' in portal
        ? preparePortalDownload(portal.data)
        : {
            block:
              typeof portal.block === 'string' &&
              /^(?:minecraft:)?[a-z0-9_.-]{1,128}$/i.test(portal.block)
                ? portal.block
                : 'STONE',
          };
    if (!download) continue;
    responseMap[portal.id] = {
      file: portal.portalID,
      creator: portal.creator || 'Unknown',
      likes: portal.likes,
      ...download,
    };
  }

  requestEvent.headers.set('Content-Type', 'application/json');
  requestEvent.send(200, JSON.stringify(responseMap));
};
