import { component$, Slot } from '@qwik.dev/core';
import { routeLoader$ } from '@qwik.dev/router';
import type { Session } from '@auth/qwik';
import { eq } from 'drizzle-orm';
import { getDB, users } from '../util/db';
import Nav from '../components/Nav';
import { MobileNav } from '../components/Elements/MobileNav';

/**
 * Read a fresh balance after actions without fetching the full profile again.
 */
export const useSessionUser = routeLoader$(async (requestEvent) => {
  const session = requestEvent.sharedMap.get('session') as Session | undefined;
  const id = session?.user?.id;
  if (!id) return null;
  const user = await getDB()
    .select({ points: users.points })
    .from(users)
    .where(eq(users.id, id))
    .get();
  return user ?? null;
});

export default component$(() => {
  const userSig = useSessionUser();

  return (
    <>
      {/* Luminescent UI Nav Component */}
      <Nav user={userSig.value} />
      <MobileNav />
      <Slot />
    </>
  );
});
