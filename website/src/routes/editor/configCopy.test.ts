import { expect, test, vi } from 'vite-plus/test';
import { type ConfigCopy, copyConfig } from './configCopy';

function config(): ConfigCopy {
  return {
    configYaml: 'Enable: true\n',
    showConfigModal: false,
    copyId: 0,
    copyStatus: 'ready',
  };
}

test('successful copies use the current YAML and leave the preview closed', async () => {
  const state = config();
  const writeText = vi.fn().mockResolvedValue(undefined);
  await copyConfig(state, { clipboard: { writeText } });
  expect(writeText).toHaveBeenCalledWith('Enable: true\n');
  expect(state.copyStatus).toBe('copied');
  expect(state.showConfigModal).toBe(false);
});

test('denied and unavailable clipboards always open the manual fallback', async () => {
  for (const browser of [
    {},
    {
      clipboard: {
        writeText: () => Promise.reject(new Error('permission denied')),
      },
    },
    {
      get clipboard(): never {
        throw new Error('blocked');
      },
    },
  ]) {
    const state = config();
    state.copyStatus = 'copied';
    await copyConfig(state, browser);
    expect(state.copyStatus).toBe('manual');
    expect(state.showConfigModal).toBe(true);
  }
});

test('a delayed clipboard operation cannot claim new edits or reopen a dismissed preview', async () => {
  const state = config();
  let finish!: () => void;
  const writeText = vi.fn(
    () =>
      new Promise<void>((resolve) => {
        finish = resolve;
      })
  );
  const inFlight = copyConfig(state, { clipboard: { writeText } });
  await copyConfig(state, { clipboard: { writeText } });
  expect(writeText).toHaveBeenCalledOnce();
  state.configYaml = 'Enable: false\n';
  finish();
  await inFlight;
  expect(state.copyStatus).toBe('ready');

  const denied = copyConfig(state, {
    clipboard: { writeText: () => Promise.reject(new Error('denied')) },
  });
  state.copyStatus = 'ready';
  await denied;
  expect(state.copyStatus).toBe('ready');
  expect(state.showConfigModal).toBe(false);
});
