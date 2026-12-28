import { component$, type QRL } from '@qwik.dev/core';
import { type blockFilter, blockPage } from './blockPage';

interface Props {
  id: string;
  label: string;
  value: string;
  filter: ReturnType<typeof blockFilter>;
  onSelect$: QRL<(key: string) => void>;
}

export const BlockPicker = component$<Props>(
  ({ id, label, value, filter, onSelect$ }) => {
    const { selected, blocks, page, pages, offset, total } = blockPage(
      value,
      filter
    );
    return (
      <div class="flex flex-col gap-2 p-2">
        <div class="flex items-center justify-between gap-2 text-xs">
          <label class="shrink-0 text-gray-400" for={id + '-search'}>
            Search {label}
          </label>
          <button
            type="button"
            class="truncate text-blue-300 underline-offset-2 enabled:hover:underline disabled:text-gray-400"
            title={selected ? 'Show ' + selected.id : value}
            disabled={!selected}
            onClick$={() => {
              filter.query = '';
              filter.page = null;
            }}
          >
            {selected?.name ?? value}
          </button>
        </div>
        <input
          id={id + '-search'}
          type="search"
          class="lum-input w-full"
          placeholder="Block name or ID"
          value={filter.query}
          onInput$={(_, input) => {
            filter.query = input.value;
            filter.page = null;
          }}
        />
        <div class="flex items-center justify-between gap-2 text-xs">
          <button
            type="button"
            class="lum-btn lum-btn-p-1"
            aria-label={'Previous ' + label}
            disabled={!page}
            onClick$={() => (filter.page = page - 1)}
          >
            Previous
          </button>
          <span role="status" class="text-gray-300">
            {total
              ? `${offset + 1}–${offset + blocks.length} of ${total}`
              : 'No matches'}
          </span>
          <button
            type="button"
            class="lum-btn lum-btn-p-1"
            aria-label={'Next ' + label}
            disabled={page + 1 >= pages}
            onClick$={() => (filter.page = page + 1)}
          >
            Next
          </button>
        </div>
        <div
          id={id}
          role="group"
          aria-label={label}
          class="grid grid-cols-6 gap-2 p-1"
        >
          {blocks.map(({ id, key, name, icon }) => (
            <button
              key={id}
              type="button"
              aria-label={name}
              aria-pressed={selected?.key === key}
              title={`${name} (${id})`}
              class="aspect-square rounded-lg border border-gray-800 bg-cover bg-center shadow-sm transition-transform hover:scale-105 focus-visible:outline-2 focus-visible:outline-white aria-pressed:border-blue-300 aria-pressed:ring-2 aria-pressed:ring-blue-400"
              style={{
                backgroundImage: `url(/editor/Images/blocks/${icon}.png)`,
                imageRendering: 'pixelated',
              }}
              onClick$={() => onSelect$(key)}
            />
          ))}
        </div>
      </div>
    );
  }
);
