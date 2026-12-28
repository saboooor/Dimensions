interface DiscordAvatar {
  id?: unknown;
  avatar?: unknown;
  discriminator?: unknown;
}

export function discordAvatar({ id, avatar, discriminator }: DiscordAvatar) {
  if (typeof id !== 'string' || !/^[0-9]{1,20}$/.test(id)) return null;
  if (typeof avatar === 'string' && /^[a-zA-Z0-9_]+$/.test(avatar)) {
    const format = avatar.startsWith('a_') ? 'gif' : 'png';
    return `https://cdn.discordapp.com/avatars/${id}/${avatar}.${format}`;
  }
  if (
    avatar != null ||
    typeof discriminator !== 'string' ||
    !/^[0-9]{1,4}$/.test(discriminator)
  )
    return null;
  const index =
    discriminator === '0'
      ? Number((BigInt(id) >> 22n) % 6n)
      : Number(discriminator) % 5;
  return `https://cdn.discordapp.com/embed/avatars/${index}.png`;
}
