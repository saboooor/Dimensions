import { component$ } from '@qwik.dev/core';
import { Label } from '@luminescent/ui-qwik';
import type { PermissionSettings } from './addonSettings';

export const PortalPermission = component$<{ rule: PermissionSettings }>(
  ({ rule }) => (
    <section
      class="lum-card flex flex-col gap-3 p-4"
      aria-labelledby="permission-title"
    >
      <h2 id="permission-title" class="text-sm font-bold">
        Player permission
      </h2>
      {rule ? (
        <>
          <Label for="permission-node" label="Permission node">
            <input
              id="permission-node"
              class="lum-input w-full text-xs"
              value={rule.node}
              placeholder="dimensions.useportal.workshop"
              spellcheck={false}
              aria-describedby="permission-help"
              onInput$={(_, input) => {
                rule.node = input.value;
              }}
            />
          </Label>
          <p id="permission-help" class="text-xs leading-relaxed text-gray-400">
            Leave blank to allow all players. To require a permission for
            ignition and travel, install the{' '}
            <a
              class="underline"
              href="/docs/addons/premium-addons/permissions-addon/"
              target="_blank"
              rel="noreferrer"
            >
              Permissions add-on
            </a>
            .
          </p>
          <label for="permission-deny" class="text-xs font-semibold">
            Denial message
          </label>
          <textarea
            id="permission-deny"
            class="lum-input min-h-16 w-full resize-y text-xs"
            value={rule.denyMessage}
            disabled={
              !rule.node.trim() || rule.node.trim().toLowerCase() === 'none'
            }
            placeholder="Leave empty for a silent denial"
            onInput$={(_, input) => {
              rule.denyMessage = input.value;
            }}
          />
        </>
      ) : (
        <p class="text-xs text-amber-300">
          Permission settings are preserved as imported. Check Addon.Permission
          in the original file.
        </p>
      )}
    </section>
  )
);
