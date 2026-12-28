export interface ConfigCopy {
  configYaml: string;
  showConfigModal: boolean;
  copyStatus: 'ready' | 'pending' | 'copied' | 'manual';
  copyId: number;
}

type Browser = { readonly clipboard?: Pick<Clipboard, 'writeText'> };

export async function copyConfig(state: ConfigCopy, browser: Browser) {
  if (state.copyStatus === 'pending') return;
  const yaml = state.configYaml;
  const request = ++state.copyId;
  state.copyStatus = 'pending';
  let copied = false;
  try {
    const clipboard = browser.clipboard;
    if (clipboard) {
      await clipboard.writeText(yaml);
      copied = true;
    }
  } catch {
    // Browser permissions or an insecure context can block clipboard access.
  }
  if (state.copyId !== request || state.copyStatus !== 'pending') return;
  if (state.configYaml !== yaml) {
    state.copyStatus = 'ready';
    return;
  }
  state.copyStatus = copied ? 'copied' : 'manual';
  if (!copied) state.showConfigModal = true;
}
