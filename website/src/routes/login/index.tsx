import { component$ } from '@qwik.dev/core';
import { Link, routeLoader$, type DocumentHead } from '@qwik.dev/router';
import type { Session } from '@auth/qwik';
import SiDiscord from 'simple-icons-qwik/icons/SiDiscord';
import { destination } from './destination';

export const useSignInPage = routeLoader$((event) => {
  const session = event.sharedMap.get('session') as Session | undefined;
  const target = destination(event.url.searchParams.get('next'));
  const expired = !!session?.user?.id && event.url.searchParams.has('expired');
  if (session?.user?.id && !expired) throw event.redirect(302, target.href);
  return { ...target, expired };
});

export default component$(() => {
  const page = useSignInPage();
  return (
    <main class="flex min-h-svh items-center justify-center p-6">
      <section class="lum-card flex w-full max-w-sm flex-col gap-5 p-8 text-center">
        <h1 class="text-2xl font-bold">
          {page.value.expired ? 'Session expired' : 'Sign in to Dimensions'}
        </h1>
        {page.value.expired ? (
          <form
            method="post"
            action="/auth/signout"
            class="flex flex-col gap-4"
          >
            <p>We could not find your profile. Sign out and try again.</p>
            <input type="hidden" name="callbackUrl" value="/login/" />
            <button type="submit" class="lum-btn justify-center">
              Sign out
            </button>
          </form>
        ) : (
          <form
            method="post"
            action="/auth/signin/discord"
            class="flex flex-col gap-4"
          >
            <p class="text-sm text-gray-300">
              Sign in with your Discord account to {page.value.purpose}.
            </p>
            <input type="hidden" name="callbackUrl" value={page.value.href} />
            <button
              type="submit"
              class="lum-btn justify-center bg-[#5865F2] font-semibold text-white"
            >
              <SiDiscord class="h-5 w-5 fill-current" />
              Sign in with Discord
            </button>
          </form>
        )}
        <Link class="text-sm text-gray-400 hover:underline" href="/">
          Back to home
        </Link>
      </section>
    </main>
  );
});

export const head: DocumentHead = { title: 'Sign in | Dimensions' };
