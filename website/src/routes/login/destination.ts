// Only resume known pages. Never carry an arbitrary URL or OAuth code into sign-in.
export function destination(next: string | null) {
  switch (next) {
    case 'points':
      return { href: '/points/', purpose: 'view your points and rewards' };
    case 'minecraft':
      return {
        href: '/linkMinecraft/',
        purpose: 'link your Minecraft account',
      };
    case 'unlink':
      return {
        href: '/linkMinecraft/?unlink=true',
        purpose: 'review your Minecraft link',
      };
    case 'paypal':
      return { href: '/linkPaypal/', purpose: 'verify your purchase' };
    default:
      return { href: '/profile/', purpose: 'open your profile' };
  }
}
