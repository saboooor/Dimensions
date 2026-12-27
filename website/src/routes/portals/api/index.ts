import type { RequestHandler } from '@qwik.dev/router';
import { eq } from 'drizzle-orm';
import { getDB, users } from '../../../util/db';
import { isAdmin } from '../../../util/auth';
import type { Session } from '@auth/qwik';
import { listPortalCards, parsePage } from '../cards';

export const onGet: RequestHandler = async (requestEvent) => {
  const page = parsePage(requestEvent.url.searchParams.get('page'));
  if (page === null) {
    requestEvent.json(400, { success: false, message: 'Invalid page.' });
    return;
  }

  const db = getDB();
  const session = requestEvent.sharedMap.get('session') as Session | undefined;
  const viewerId = session?.user?.id;
  const showAll = requestEvent.url.searchParams.get('showAll') === 'true';

  try {
    const viewer =
      showAll && viewerId
        ? await db
            .select({ rank: users.rank })
            .from(users)
            .where(eq(users.id, viewerId))
            .get()
        : null;
    const result = await listPortalCards(db, page, viewerId, isAdmin(viewer));
    requestEvent.json(200, { success: true, ...result });
  } catch (err) {
    console.error('API Portals error:', err);
    requestEvent.json(500, { success: false, message: 'Server error' });
  }
};
