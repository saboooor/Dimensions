type Accounts = {
  discordAccount: string | null;
  minecraftAccount: string | null;
  paypalVerified: boolean | null;
};

// A bookmarked return URL must not claim a link the user has since removed.
export function linkNotice(params: URLSearchParams, account: Accounts) {
  switch (params.get('error')) {
    case 'discord_no_code':
    case 'discord_link_failed':
      return {
        success: false,
        message: 'Could not link your Discord account. Please try again.',
      };
  }
  switch (params.get('success')) {
    case 'discord_linked':
      if (account.discordAccount)
        return { success: true, message: 'Discord account linked.' };
      break;
    case 'minecraft_linked':
      if (account.minecraftAccount)
        return { success: true, message: 'Minecraft account linked.' };
      break;
    case 'minecraft_unlinked':
      if (!account.minecraftAccount)
        return { success: true, message: 'Minecraft account unlinked.' };
      break;
    case 'paypal_linked':
      if (account.paypalVerified)
        return { success: true, message: 'PayPal purchase verified.' };
  }
  return null;
}
