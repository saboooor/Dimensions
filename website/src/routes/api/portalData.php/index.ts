import { type RequestHandler } from '@qwik.dev/router';
import type { Session } from '@auth/qwik';
import { dump } from 'js-yaml';
import { getDB } from '~/util/db';
import { listDownloads } from './catalog';

// Helper to convert flat state to nested object for YAML conversion
function toNested(state: Record<string, any>) {
  const result: Record<string, any> = {};
  for (const key of Object.keys(state)) {
    const val = state[key];
    if (val === 'skip' || val === undefined) continue;

    if (key.indexOf('.') === -1) {
      result[key] = val;
    } else {
      const parts = key.split('.');
      let obj = result;
      for (let j = 0; j < parts.length; j++) {
        if (j === parts.length - 1) {
          obj[parts[j]] = val;
        } else {
          if (!obj[parts[j]] || typeof obj[parts[j]] !== 'object') {
            obj[parts[j]] = {};
          }
          obj = obj[parts[j]];
        }
      }
    }
  }
  return result;
}

export const onGet: RequestHandler = async (requestEvent) => {
  const rawUuid = requestEvent.url.searchParams.get('all') || '';
  const session = requestEvent.sharedMap.get('session') as Session | undefined;
  const portalsList = await listDownloads(getDB(), rawUuid, session?.user?.id);

  const responseMap: Record<string, any> = {};

  for (const portal of portalsList) {
    let blockMaterial = 'STONE';
    let yamlString = '';

    try {
      // Parse portal save string
      const parsedData = JSON.parse(portal.data);
      const portalState = parsedData.data || {};

      // Extract frame material (defaults to STONE if not found)
      blockMaterial = portalState['Portal.Frame.Material'] || 'STONE';

      // Convert to nested object and then to YAML
      const nested = toNested(portalState);
      yamlString = dump(nested);
    } catch (e) {
      console.error(`Failed to parse portal data for ID ${portal.id}`, e);
    }

    responseMap[portal.id.toString()] = {
      file: portal.portalID,
      creator: portal.creator || 'Unknown',
      likes: portal.likes,
      block: blockMaterial,
      yml: yamlString,
    };
  }

  requestEvent.headers.set('Cache-Control', 'private, no-store');
  requestEvent.headers.set('Content-Type', 'application/json');
  requestEvent.send(200, JSON.stringify(responseMap));
};
