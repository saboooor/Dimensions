import type { RequestHandler } from '@qwik.dev/router';
import { renderPortal } from './render';

export const onGet: RequestHandler = async (event) => {
  const assets = (event.platform.env as Env | undefined)?.ASSETS;
  try {
    const bytes = await renderPortal(
      event.url.searchParams.get('images') ?? '',
      (path) => {
        const request = new Request(new URL(path, event.url.origin));
        return assets ? assets.fetch(request) : fetch(request);
      }
    );
    event.headers.set('Content-Type', 'image/png');
    event.headers.set('Cache-Control', 'public, max-age=86400');
    event.send(200, bytes);
  } catch (error) {
    console.error('Could not render the portal preview', error);
    event.send(500, 'Could not render the portal preview.');
  }
};
