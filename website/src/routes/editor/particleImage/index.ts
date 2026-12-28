import type { RequestHandler } from '@qwik.dev/router';
import { particleImage } from './render';

export const onGet: RequestHandler = (event) => {
  const bytes = particleImage(event.url.searchParams.get('color'));
  event.headers.set('Content-Type', 'image/png');
  event.headers.set('Cache-Control', 'public, max-age=86400');
  event.send(200, bytes);
};
