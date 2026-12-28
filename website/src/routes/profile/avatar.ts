export const avatarLimit = 1024 * 1024;
export const avatarTypes = [
  'image/png',
  'image/jpeg',
  'image/gif',
  'image/webp',
];
export const avatarSizeError = 'Choose an image up to 1 MiB.';
const invalid = 'Choose a PNG, JPEG, GIF or WebP image.';

// FileReader sends a base64 data URL. Bound it before decoding, then check
// the actual byte count because the last base64 group may contain padding.
export function avatarError(data: string): string | null {
  if (data.length > 32 + 4 * Math.ceil(avatarLimit / 3)) return avatarSizeError;
  const header = /^data:(image\/[a-z]+);base64,/.exec(data);
  if (!header || !avatarTypes.includes(header[1])) return invalid;
  let bytes: string;
  try {
    bytes = atob(data.slice(header[0].length));
  } catch {
    return invalid;
  }
  if (bytes.length > avatarLimit) return avatarSizeError;
  if (bytes.length < 16) return invalid;
  switch (header[1]) {
    case 'image/png':
      return bytes.startsWith('\x89PNG\r\n\x1a\n') &&
        bytes.slice(12, 16) === 'IHDR'
        ? null
        : invalid;
    case 'image/jpeg':
      return bytes.startsWith('\xff\xd8\xff') ? null : invalid;
    case 'image/gif':
      return bytes.startsWith('GIF87a') || bytes.startsWith('GIF89a')
        ? null
        : invalid;
    case 'image/webp':
      return bytes.startsWith('RIFF') && bytes.slice(8, 15) === 'WEBPVP8'
        ? null
        : invalid;
    default:
      return invalid;
  }
}
