import { type EditorState, sameSnapshot, snapshot } from './history';
import { buildProject } from './project';
import { savedProject, type PortalProject } from './projectSchema';

export class SaveError extends Error {}

interface Target {
  id: number;
  original?: string;
}

export async function saveDraft(
  store: EditorState,
  project: PortalProject | null,
  target: Target,
  thumbnail?: string,
  send: (url: string, init: RequestInit) => Promise<Response> = fetch
) {
  const before = snapshot(store);
  const name = store.portalID;
  const original = savedProject(
    JSON.stringify(buildProject(store, project)),
    name
  );
  if (!original)
    throw new SaveError('Check your portal settings before saving.');

  const form = new FormData();
  form.set('portalID', name);
  form.set('savePortal', original);
  if (target.id) form.set('saveMode', target.original ? 'update' : 'copy');
  if (target.original) form.set('original', target.original);
  if (thumbnail) form.set('portalIMG', thumbnail);
  const url = target.id ? '/editor/?portal=' + target.id : '/editor/';
  const response = await send(url, {
    method: 'POST',
    headers: { Accept: 'application/json' },
    signal: AbortSignal.timeout(30000),
    body: form,
  });
  if (!response.ok) {
    throw new SaveError(
      response.status === 409
        ? 'The design is invalid or changed in another tab. Check your settings before reloading.'
        : 'Could not save. Check your sign-in and try again.'
    );
  }
  const { id }: { id: number } = await response.json();
  if (
    !Number.isSafeInteger(id) ||
    id < 1 ||
    (target.original && id !== target.id)
  )
    throw new SaveError(
      'Unexpected save response. Check your saved portals before retrying.'
    );

  // Preserve edits made while either the request or the response body was pending.
  return { id, original, changed: !sameSnapshot(before, snapshot(store)) };
}
