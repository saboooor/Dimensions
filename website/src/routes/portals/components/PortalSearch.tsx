import { component$ } from '@qwik.dev/core';
import Search from 'lucide-icons-qwik/icons/Search';
import { queryLimit } from '../search/query';

export const PortalSearch = component$<{ query?: string; showAll: boolean }>(
  ({ query, showAll }) => (
    <form
      method="get"
      action="/portals/search/"
      role="search"
      class="flex w-full max-w-2xl gap-2"
    >
      <input
        class="lum-input min-w-0 flex-1"
        type="search"
        name="q"
        value={query}
        required
        maxLength={queryLimit}
        aria-label="Search portals by name or creator"
        placeholder="Portal name or creator"
      />
      {showAll && <input type="hidden" name="showAll" value="true" />}
      <button
        class="lum-btn flex cursor-pointer items-center gap-2 font-semibold"
        type="submit"
      >
        <Search size={16} />
        Search
      </button>
    </form>
  )
);
