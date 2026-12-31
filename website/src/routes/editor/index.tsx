import {
  component$,
  noSerialize,
  type NoSerialize,
  useComputed$,
  useContextProvider,
  useSignal,
  useStore,
  useTask$,
  useVisibleTask$,
  $,
} from '@qwik.dev/core';
import Accordion, { openItemsContext } from '~/components/Elements/Accordion';
import { ButtonContainer } from '~/components/Elements/ButtonContainer';
import { routeLoader$, type RequestHandler } from '@qwik.dev/router';
import { and, eq } from 'drizzle-orm';
import { YamlConverter } from './lib/yaml';
import { saveDraft, SaveError } from './saveDraft';
import { changeVisibility } from './visibility';
import Grid3x3 from 'lucide-icons-qwik/icons/Grid';
import RotateCcw from 'lucide-icons-qwik/icons/RotateCcw';
import RotateCw from 'lucide-icons-qwik/icons/RotateCw';
import CloudUpload from 'lucide-icons-qwik/icons/CloudUpload';
import Lock from 'lucide-icons-qwik/icons/Lock';
import Download from 'lucide-icons-qwik/icons/Download';
import FolderOpen from 'lucide-icons-qwik/icons/FolderOpen';
import { downloadFile } from './downloadFile';
import { copyConfig, type ConfigCopy } from './configCopy';
import { particleBundle, ParticlePackError } from './particlePack';
import { openProjectFile, projectFile, ProjectFileError } from './projectFile';
import Clipboard from 'lucide-icons-qwik/icons/Clipboard';
import Eye from 'lucide-icons-qwik/icons/Eye';
import EyeOff from 'lucide-icons-qwik/icons/EyeOff';
import Trash2 from 'lucide-icons-qwik/icons/Trash2';
import BookOpen from 'lucide-icons-qwik/icons/BookOpen';
import Palette from 'lucide-icons-qwik/icons/Palette';
import Sliders from 'lucide-icons-qwik/icons/Sliders';
import Puzzle from 'lucide-icons-qwik/icons/Puzzle';
import Boxes from 'lucide-icons-qwik/icons/Boxes';
import Box from 'lucide-icons-qwik/icons/Box';
import Maximize2 from 'lucide-icons-qwik/icons/Maximize2';
import ZoomIn from 'lucide-icons-qwik/icons/ZoomIn';
import ZoomOut from 'lucide-icons-qwik/icons/ZoomOut';
import Sparkles from 'lucide-icons-qwik/icons/Sparkles';
import Pause from 'lucide-icons-qwik/icons/Pause';
import Play from 'lucide-icons-qwik/icons/Play';
import StepForward from 'lucide-icons-qwik/icons/StepForward';
import { layerMoves, ParticlePreview } from './particlePreview';
import Library from 'lucide-icons-qwik/icons/Library';
import Plus from 'lucide-icons-qwik/icons/Plus';
import Layers from 'lucide-icons-qwik/icons/Layers';
import Copy from 'lucide-icons-qwik/icons/Copy';
import X from 'lucide-icons-qwik/icons/X';
import Circle from 'lucide-icons-qwik/icons/Circle';
import Check from 'lucide-icons-qwik/icons/Check';
import { createHistory, snapshot, record, step, shortcut } from './history';
import FileText from 'lucide-icons-qwik/icons/FileText';

import { sourceWorldsHint } from './sourceWorlds';
import { maxFrameSize } from './frameSize';
import { EntityTravelPanel } from './EntityTravelPanel';
import { ExitDimension } from './ExitDimension';
import { EditorNumber } from './EditorNumber';
import { ParticleTransform } from './ParticleTransform';
import { ColorPicker, Label, Toggle } from '@luminescent/ui-qwik';
import { getDB, userPortals } from '~/util/db';
import {
  buildProject,
  exitSettings,
  initialDesign,
  portalPreview,
  validPortalName,
} from './project';
import { loadPortal, parsePortalId, parseProject, savePortal } from './storage';
import { Settings } from './lib/settings';
import { Session } from '@auth/qwik';
import { WeatherPanel } from './WeatherPanel';
import { GeneratorPanel } from './GeneratorPanel';
import { generatorIssue, invalidGeneratorTarget } from './addonSettings';
import { DaylightPanel } from './DaylightPanel';
import { PortalPermission } from './PermissionSettings';
import { BlockPicker } from './BlockPicker';
import { blockFilter } from './blockPage';
import registeredAddons from '~/lib/registered-addons.json';
import { Viewport as ViewportCanvas } from './lib/viewport';
import {
  ShapeDefaults,
  ShapeParamLabels,
  ShapeParamRanges,
  ShapeIconComponents,
  PresetIconComponents,
} from '~/routes/editor/lib/shapes';
import { Presets } from '~/routes/editor/lib/presets';
import {
  duplicateLayer,
  instantiateLayer,
  particleTypes,
  serverParticleType,
} from './layers';
import { Utils } from '~/routes/editor/lib/utils';
import type { LayerData, ParticleConfig } from '~/routes/editor/lib/types';

// The checklist needs labels only. Server configuration lives in the portal data.
const addonChecklist = registeredAddons.map(({ name, description }) => ({
  name,
  description,
}));

type EditorTab = 'design' | 'particles' | 'settings' | 'addons';

function initialTab(value: string | null): EditorTab {
  return value === 'particles' || value === 'settings' || value === 'addons'
    ? value
    : 'design';
}

function layerHex({ r, g, b }: ParticleConfig['color'], picked: string) {
  const hex = Utils.rgbToHex(r, g, b);
  const same = Utils.hexToRgb(picked);
  return picked && Utils.rgbToHex(same.r, same.g, same.b) === hex
    ? picked
    : hex;
}

function savedEditorUrl(portalId: number, tab: EditorTab) {
  return (
    `/editor/?portal=${portalId}` + (tab === 'design' ? '' : '&tab=' + tab)
  );
}

/**
 * Loader to fetch details needed by the portal editor.
 */
export const usePortalEditorLoader = routeLoader$(async (requestEvent) => {
  const portalId = parsePortalId(requestEvent.url.searchParams.get('portal'));
  const session = requestEvent.sharedMap.get('session') as Session | undefined;
  const userId = session?.user?.id;
  const portalRow = portalId
    ? await loadPortal(getDB(), portalId, userId)
    : undefined;
  if (portalId === null || (portalId && !portalRow)) {
    throw requestEvent.redirect(302, '/editor/');
  }

  const isOwner = !!userId && portalRow?.maker === userId;
  const project = portalRow ? parseProject(portalRow.data) : null;
  return {
    tab: initialTab(requestEvent.url.searchParams.get('tab')),
    addonsList: addonChecklist,
    isLoggedIn: !!userId,
    isOwner,
    portalId,
    project,
    original: isOwner && project ? portalRow?.data : undefined,
    portalName: portalRow?.portalID ?? '',
    portalPublic: portalRow ? portalRow.public : 0,
    saveLabel: portalId > 0 ? (isOwner ? 'Update' : 'Copy') : 'Save',
  };
});

/**
 * Handler for portal editor POST requests (save, toggle public, delete).
 */
export const onPost: RequestHandler = async (requestEvent) => {
  const session = requestEvent.sharedMap.get('session') as Session | undefined;
  if (!session?.user?.id) {
    requestEvent.send(401, 'Unauthorized');
    return;
  }

  const db = getDB();
  const formData = await requestEvent.request.formData();

  if (formData.has('savePortal')) {
    const id = parsePortalId(requestEvent.url.searchParams.get('portal'));
    const rowId =
      id === null ? null : await savePortal(db, session.user.id, id, formData);
    if (!rowId) {
      requestEvent.send(409, 'Invalid or outdated portal design.');
      return;
    }
    if (requestEvent.request.headers.get('Accept') === 'application/json') {
      requestEvent.json(200, { id: rowId });
      return;
    }
    throw requestEvent.redirect(302, `/editor/?portal=${rowId}`);
  }

  if (formData.has('togglePublic')) {
    const raw = requestEvent.url.searchParams.get('portal') ?? '';
    const portalId = Number(raw);
    if (!/^\d+$/.test(raw) || !Number.isSafeInteger(portalId) || portalId < 1) {
      requestEvent.send(400, 'Invalid portal ID.');
      return;
    }
    const visibility = await changeVisibility(
      db,
      session.user.id,
      portalId,
      formData.get('public')
    );
    if (visibility === null) {
      requestEvent.send(404, 'Portal or visibility setting unavailable.');
      return;
    }
    if (requestEvent.request.headers.get('Accept') === 'application/json') {
      requestEvent.json(200, { public: visibility });
      return;
    }
    throw requestEvent.redirect(302, `/editor/?portal=${portalId}`);
  }

  if (formData.has('deletePortal')) {
    const raw = requestEvent.url.searchParams.get('portal') ?? '';
    const portalId = Number(raw);
    if (!/^\d+$/.test(raw) || !Number.isSafeInteger(portalId) || portalId < 1) {
      requestEvent.send(400, 'Invalid portal ID.');
      return;
    }
    const [deleted] = await db
      .delete(userPortals)
      .where(
        and(
          eq(userPortals.id, portalId),
          eq(userPortals.maker, session.user.id)
        )
      )
      .returning({ id: userPortals.id });
    if (!deleted) {
      requestEvent.send(404, 'Portal unavailable.');
      return;
    }
    if (requestEvent.request.headers.get('Accept') === 'application/json') {
      requestEvent.json(200, { id: deleted.id });
      return;
    }
    throw requestEvent.redirect(302, '/editor/');
  }

  requestEvent.send(400, 'Bad Request');
};

export default component$(() => {
  const loaderSig = usePortalEditorLoader();
  const saving = useSignal(false);
  const saved = useSignal<{ id: number; original: string }>();
  const opening = useSignal(false);
  const publishing = useSignal(false);
  const deleting = useSignal(false);
  const busy = useComputed$(
    () => saving.value || opening.value || publishing.value || deleting.value
  );
  const deleteError = useSignal('');
  const deleteDesign = $(async () => {
    if (busy.value || !loaderSig.value.isOwner) return;
    const id = loaderSig.value.portalId;
    if (
      !window.confirm(
        `Permanently delete saved portal #${id} and its likes? This cannot be undone.`
      )
    )
      return;
    deleting.value = true;
    deleteError.value = '';
    try {
      const form = new FormData();
      form.set('deletePortal', 'true');
      const response = await fetch(`/editor/?portal=${id}`, {
        method: 'POST',
        headers: { Accept: 'application/json' },
        signal: AbortSignal.timeout(30000),
        body: form,
      });
      if (!response.ok) throw new Error('Delete failed');
      const result: { id: number } = await response.json();
      if (result.id !== id) throw new Error('Unexpected deletion response');
      window.location.replace('/editor/');
    } catch {
      deleteError.value =
        'Could not delete this portal. Check your sign-in and retry.';
      deleting.value = false;
    }
  });

  const canvasRef = useSignal<HTMLCanvasElement>();
  const viewport = useSignal<NoSerialize<ViewportCanvas>>();
  const previewUnavailable = useSignal(false);
  const canvasAttempt = useSignal(0);
  const yamlOutput = useSignal<HTMLTextAreaElement>();

  const published = useSignal(loaderSig.value.portalPublic === 1);
  const visibilityError = useSignal('');
  const setVisibility = $(async () => {
    if (busy.value || !loaderSig.value.isOwner) return;
    if (
      !published.value &&
      !window.confirm('Publish the last saved version to Community Portals?')
    )
      return;
    publishing.value = true;
    visibilityError.value = '';
    try {
      const form = new FormData();
      form.set('togglePublic', 'true');
      form.set('public', published.value ? '0' : '1');
      const response = await fetch(window.location.href, {
        method: 'POST',
        headers: { Accept: 'application/json' },
        signal: AbortSignal.timeout(30000),
        body: form,
      });
      if (!response.ok) throw new Error('Visibility update failed');
      const result: { public: number } = await response.json();
      if (result.public !== 0 && result.public !== 1)
        throw new Error('Invalid visibility');
      published.value = result.public === 1;
    } catch {
      visibilityError.value =
        'Could not change visibility. Check your sign-in and retry.';
    } finally {
      publishing.value = false;
    }
  });

  const openItems = useSignal<string[]>(['frame', 'portal', 'size']);
  useContextProvider(openItemsContext, openItems);

  const project = loaderSig.value.project;
  const unreadable = loaderSig.value.portalId > 0 && !project;
  const fileNotice = useSignal('');
  const fileError = useSignal('');
  const packNotice = useSignal('');
  const packError = useSignal('');
  const saveError = useSignal('');
  const layers: LayerData[] =
    project?.particleLayers ?? Presets.definitions.Fireflies.layers;

  const store = useStore({
    ...initialDesign(project, loaderSig.value.portalName),
    fileBase: null as string | null,
    activeTab: loaderSig.value.tab,
    frameFilter: blockFilter(),
    portalFilter: blockFilter(),
    addons: loaderSig.value.addonsList.map((a) => ({
      name: a.name,
      description: a.description,
      enabled: project?.addons.includes(a.name) ?? false,
    })),
    particleLayers: layers.map<LayerData>((layer, index) => ({
      ...Utils.deepClone(layer),
      id: layer.id || `layer-${index}`,
    })),
    selectedParticleLayerId: layers.length ? layers[0].id || 'layer-0' : null,
    particleFreq: project?.particleFreq ?? 20,
    showParticlePresetsModal: false,
    showAddParticleLayerModal: false,
    showConfigModal: false,
    configYaml: '',
    copyStatus: 'ready' as ConfigCopy['copyStatus'],
    copyId: 0,
  });

  const exit = useComputed$(() => exitSettings(store, project));
  const worldHint = useComputed$(() =>
    sourceWorldsHint(store.allowedWorlds ?? '')
  );
  const generatorError = useComputed$(() =>
    generatorIssue(store.generator, store.targetWorld)
  );
  const validName = useComputed$(() => validPortalName(store.portalID));

  const canExport = useComputed$(
    () => validName.value && !generatorError.value
  );
  const saveDesign = $(async () => {
    if (busy.value || unreadable || !canExport.value) return;
    saveError.value = '';
    saving.value = true;
    const page = window.location.href;
    try {
      const result = await saveDraft(
        store,
        project,
        saved.value ?? {
          id: loaderSig.value.portalId,
          original: loaderSig.value.original,
        },
        portalPreview(viewport.value?.canvas)
      );
      if (result.changed || window.location.href !== page) {
        saved.value = { id: result.id, original: result.original };
        return;
      }
      window.location.assign(savedEditorUrl(result.id, store.activeTab));
    } catch (error) {
      saveError.value =
        error instanceof SaveError
          ? error.message
          : 'Could not confirm the save. Your edits are still here. Check your saved portals before retrying.';
    } finally {
      saving.value = false;
    }
  });

  const generateYaml = $(() => {
    const { data } = buildProject(store, project);
    const yaml = YamlConverter.convert(Settings.toNested(data));
    if (store.configYaml !== yaml) {
      store.copyStatus = 'ready';
      store.configYaml = yaml;
    }
  });

  // Auto-update configYaml for sidebar preview
  // eslint-disable-next-line qwik/no-use-visible-task
  useVisibleTask$(({ track }) => {
    track(() => store.fileBase);
    track(() => store.portalID);
    track(() => store.portalEnabled);
    track(() => store.orientation);
    track(() => store.permission?.node);
    track(() => store.permission?.denyMessage);
    track(() => store.messageOnUse);
    track(() => store.daylight?.start);
    track(() => store.daylight?.stop);
    track(() => store.daylight?.denyMessage);
    track(() => store.generator?.name);
    track(() => store.generator?.environment);
    track(() => store.generator?.seed);
    track(() => store.generator?.platform);
    track(() => store.weather?.clear);
    track(() => store.weather?.rain);
    track(() => store.weather?.thunder);
    track(() => store.weather?.denyMessage);
    track(() => store.lightLevel);
    track(() => store.frameBlock);
    track(() => store.portalBlock);
    track(() => store.lighterBlock);
    track(() => store.width);
    track(() => store.height);
    track(() => store.maxWidth);
    track(() => store.maxHeight);
    track(() => store.targetWorld);
    track(() => store.allowedWorlds);
    track(() => store.teleportDelay);
    track(() => store.entityTravel?.mode);
    track(() => store.entityTravel?.mobs);
    track(() => store.enableParticles);
    track(() => store.exitPortalEnable);
    track(() => store.exitWidth);
    track(() => store.exitHeight);
    track(() => store.addons.map((addon) => addon.enabled));

    void generateYaml();
  });

  const downloadYaml = $(async () => {
    await generateYaml();
    const id = store.portalID;
    if (!canExport.value) return;
    downloadFile(
      new File([store.configYaml], id + '.yml', { type: 'text/yaml' })
    );
  });

  const copyYaml = $(async () => {
    if (generatorError.value) return;
    await generateYaml();
    await copyConfig(store, navigator);
  });

  // eslint-disable-next-line qwik/no-use-visible-task
  useVisibleTask$(({ track, cleanup }) => {
    const status = track(() => store.copyStatus);
    if (status === 'manual') {
      const output = track(() => yamlOutput.value);
      output?.focus();
      output?.select();
    } else if (status === 'copied') {
      const timer = setTimeout(() => {
        store.copyStatus = 'ready';
      }, 2000);
      cleanup(() => clearTimeout(timer));
    }
  });

  // The canvas owns one renderer for its lifetime, including across design edits.
  const preview = useSignal<NoSerialize<ParticlePreview>>();
  const paused = useSignal(false);
  const previewFloor = useSignal(false);
  const horizontal = useComputed$(
    () =>
      store.orientation === 'horizontal' ||
      (store.orientation === 'both' && previewFloor.value)
  );
  const previewHeight = useComputed$(() =>
    horizontal.value ? store.width : store.height
  );

  // eslint-disable-next-line qwik/no-use-visible-task
  useVisibleTask$(({ track, cleanup }) => {
    const canvas = track(() => canvasRef.value);
    if (!canvas) return;
    const unmount = ViewportCanvas.mount(canvas, (view) => {
      preview.value?.stop();
      previewUnavailable.value = !view;
      viewport.value = view ? noSerialize(view) : undefined;
      preview.value = view
        ? noSerialize(new ParticlePreview(view, () => store.particleLayers))
        : undefined;
    });
    cleanup(() => {
      preview.value?.stop();
      preview.value = undefined;
      viewport.value = undefined;
      unmount();
    });
  });

  // eslint-disable-next-line qwik/no-use-visible-task
  useVisibleTask$(({ track }) => {
    const view = track(() => viewport.value);
    if (!view) return;
    view.setPortal(
      track(() => store.frameBlock),
      track(() => store.portalBlock),
      track(() => store.width),
      track(() => previewHeight.value)
    );
    view.setHorizontal(track(() => horizontal.value));
    view.start();
  });

  // eslint-disable-next-line qwik/no-use-visible-task
  useVisibleTask$(({ track }) => {
    const playback = track(() => preview.value);
    if (!playback) return;
    const active = track(
      () =>
        store.activeTab === 'particles' &&
        store.particleLayers.some((layer) => layer.enabled)
    );
    if (!active) {
      playback.stop();
      return;
    }
    const freeze = track(() => paused.value);
    const moving =
      !freeze && track(() => store.particleLayers.some(layerMoves));
    if (!moving)
      track(() =>
        JSON.stringify([store.width, previewHeight.value, store.particleLayers])
      );
    playback.sync(freeze, moving);
  });

  const exportParticles = $(() => {
    if (generatorError.value) return;
    packNotice.value = packError.value = '';
    try {
      const { file, count } = particleBundle(
        store.portalID,
        buildProject(store, project).data,
        store.particleFreq,
        viewport.value?.captureParticles() ?? []
      );
      downloadFile(file);
      packNotice.value = `Exported ${count} points in ${file.name}. Review both files before copying them into plugins/Dimensions/.`;
    } catch (error) {
      packError.value =
        error instanceof ParticlePackError
          ? error.message
          : 'Could not export the portal and particle pack.';
    }
  });

  const addParticleLayer = $((type: string) => {
    const count = store.particleLayers.length + 1;
    if (!Object.hasOwn(ShapeDefaults, type)) return;
    const defaults = { ...ShapeDefaults[type] };
    const newLayer: LayerData = {
      id: Utils.generateId(),
      name: Utils.capitalize(type) + ' ' + count,
      enabled: true,
      section: 'main',
      particle: {
        type: 'REDSTONE',
        color: { r: 255, g: 180, b: 50 },
        size: 1.0,
      },
      shape: { type, params: defaults },
      position: { x: 0, y: 0, z: 0 },
      animation: { rotate: false, rotateSpeed: 1.0, float: false },
    };
    store.particleLayers = [...store.particleLayers, newLayer];
    store.selectedParticleLayerId = newLayer.id || null;
    store.showAddParticleLayerModal = false;
  });

  const deleteParticleLayer = $((id: string) => {
    store.particleLayers = store.particleLayers.filter((l) => l.id !== id);
    if (store.selectedParticleLayerId === id) {
      store.selectedParticleLayerId = store.particleLayers[0]?.id || null;
    }
  });

  const toggleParticleLayer = $((id: string) => {
    const layer = store.particleLayers.find((l) => l.id === id);
    if (layer) layer.enabled = !layer.enabled;
  });

  const applyPreset = $((presetName: string) => {
    const def = Presets.definitions[presetName];
    if (def) {
      store.particleLayers = def.layers.map(instantiateLayer);
      store.particleFreq = def.frequency || 20;
      store.selectedParticleLayerId = store.particleLayers[0]?.id || null;
      store.showParticlePresetsModal = false;
    }
  });

  const history = useStore(createHistory());

  const saveFile = $(() => {
    if (generatorError.value) return;
    fileNotice.value = fileError.value = '';
    try {
      const file = projectFile(store, project);
      downloadFile(file);
      fileNotice.value = 'Project downloaded as ' + file.name;
    } catch (error) {
      fileError.value =
        error instanceof ProjectFileError
          ? error.message
          : 'Could not download the project file.';
    }
  });

  const openFile = $(async (input: HTMLInputElement) => {
    const file = input.files?.[0];
    input.value = '';
    if (!file || busy.value) return;
    opening.value = true;
    fileNotice.value = fileError.value = '';
    try {
      await openProjectFile(file, store, history);
      saveError.value = '';
      fileNotice.value =
        'Opened ' + file.name + '. Undo restores your previous draft.';
    } catch (error) {
      fileError.value =
        error instanceof ProjectFileError
          ? error.message
          : 'Could not read the project file. Your draft is unchanged.';
    } finally {
      opening.value = false;
    }
  });

  useTask$(({ track }) => {
    record(
      history,
      track(() => snapshot(store))
    );
  });

  // eslint-disable-next-line qwik/no-use-visible-task
  useVisibleTask$(({ cleanup }) => {
    const onKeyDown = (event: KeyboardEvent) => {
      if (deleting.value) return;
      const direction = shortcut(event);
      if (!direction) return;
      event.preventDefault();
      step(history, store, direction);
    };
    document.addEventListener('keydown', onKeyDown);
    cleanup(() => document.removeEventListener('keydown', onKeyDown));
  });

  const canPreviewParticles =
    !!preview.value && store.particleLayers.some((layer) => layer.enabled);
  const selectedParticleLayer = store.particleLayers.find(
    (l) => l.id === store.selectedParticleLayerId
  );
  // The picker replaces its text whenever this changes, so hand back exactly
  // what was picked or typed for as long as it is still the layer's color.
  const pickedHex = useSignal('');
  const particleHex =
    selectedParticleLayer &&
    layerHex(selectedParticleLayer.particle.color, pickedHex.value);
  const particleType =
    selectedParticleLayer &&
    serverParticleType(selectedParticleLayer.particle.type);

  return (
    <section
      inert={deleting.value}
      class="relative flex min-h-svh flex-col overflow-hidden p-6 pt-20"
      style={{ '--lum-border-radius': '1.5rem' }}
    >
      <div
        class="mx-auto flex w-full max-w-4xl flex-col gap-6 text-gray-100 xl:max-w-5xl 2xl:max-w-6xl"
        id="app"
      >
        <header
          aria-label="Portal editor controls"
          class="lum-card flex flex-wrap items-center gap-4 p-4 sm:flex-row"
        >
          <h1 class="flex items-center gap-2 font-bold">
            <Grid3x3 size={18} />
            Portal editor
          </h1>

          <Label for="portalID" label="Portal ID">
            <input
              type="text"
              id="portalID"
              aria-invalid={!validName.value}
              aria-describedby={
                validName.value ? undefined : 'portal-name-hint'
              }
              class="lum-input w-36"
              value={store.portalID}
              onInput$={(e) => {
                store.portalID = (e.target as HTMLInputElement).value;
              }}
              spellcheck={false}
            />
          </Label>

          <div class="flex flex-wrap items-center gap-2 sm:ml-auto">
            <button
              class="flex h-9 w-9 cursor-pointer items-center justify-center bg-gray-950 text-gray-300 transition-all hover:border-gray-700 hover:text-white disabled:pointer-events-none disabled:opacity-20"
              title="Undo (Ctrl/⌘ Z)"
              aria-label="Undo"
              onClick$={() => step(history, store, 'undo')}
              disabled={!history.past.length}
            >
              <RotateCcw size={16} />
            </button>
            <button
              class="flex h-9 w-9 cursor-pointer items-center justify-center bg-gray-950 text-gray-300 transition-all hover:border-gray-700 hover:text-white disabled:pointer-events-none disabled:opacity-20"
              title="Redo (Ctrl/⌘ Shift Z)"
              aria-label="Redo"
              onClick$={() => step(history, store, 'redo')}
              disabled={!history.future.length}
            >
              <RotateCw size={16} />
            </button>
            <div class="mx-1 h-6 w-px bg-gray-800"></div>

            {loaderSig.value.isLoggedIn ? (
              <button
                type="button"
                onClick$={saveDesign}
                disabled={busy.value || unreadable || !canExport.value}
                class="flex h-9 cursor-pointer items-center gap-1.5 rounded-xl bg-gradient-to-r from-gray-600 to-gray-500 px-4 text-xs font-bold tracking-wider text-white uppercase shadow-md transition-all hover:from-gray-500 hover:to-gray-400"
              >
                <CloudUpload size={16} />
                <span>
                  {saving.value
                    ? 'Saving…'
                    : saved.value
                      ? 'Update'
                      : loaderSig.value.saveLabel}
                </span>
              </button>
            ) : (
              <button
                class="flex h-9 cursor-not-allowed items-center gap-1.5 bg-gray-900 px-4 text-xs font-bold tracking-wider text-gray-500 uppercase"
                disabled
                title="Log in to save"
              >
                <Lock size={16} />
                <span>Save</span>
              </button>
            )}

            <button
              class="flex h-9 cursor-pointer items-center gap-1.5 bg-gray-950 px-4 text-xs font-bold tracking-wider text-gray-200 uppercase transition-all hover:border-gray-700 hover:bg-gray-900"
              aria-label="Download portal YAML"
              disabled={!canExport.value}
              onClick$={() => void downloadYaml()}
            >
              <Download size={16} />
              <span>Download</span>
            </button>
            <button
              class="flex h-9 w-9 cursor-pointer items-center justify-center bg-gray-950 text-gray-300 transition-all hover:border-gray-700 hover:text-white"
              aria-label="Preview YAML"
              title="Preview YAML"
              onClick$={() => {
                void generateYaml();
                store.showConfigModal = true;
              }}
            >
              <Clipboard size={16} />
            </button>

            {loaderSig.value.isOwner && (
              <>
                <div class="mx-1 h-6 w-px bg-gray-800"></div>
                {visibilityError.value && (
                  <span role="alert" class="text-xs text-red-400">
                    {visibilityError.value}
                  </span>
                )}
                <button
                  type="button"
                  onClick$={setVisibility}
                  disabled={busy.value}
                  aria-busy={publishing.value}
                  class="flex h-9 cursor-pointer items-center gap-1.5 bg-gray-950 px-4 text-xs font-bold tracking-wider text-gray-200 uppercase transition-all hover:border-gray-700 hover:bg-gray-900"
                >
                  {published.value ? <EyeOff size={16} /> : <Eye size={16} />}
                  <span aria-live="polite">
                    {publishing.value
                      ? 'Updating…'
                      : published.value
                        ? 'Make private'
                        : 'Publish'}
                  </span>
                </button>
                <button
                  type="button"
                  onClick$={deleteDesign}
                  disabled={busy.value}
                  aria-busy={deleting.value}
                  class="flex h-9 cursor-pointer items-center gap-1.5 rounded-xl border border-red-900/40 bg-red-950/40 px-4 text-xs font-bold tracking-wider text-red-400 uppercase transition-all hover:border-red-800 hover:bg-red-900/20"
                >
                  <Trash2 size={16} />
                  <span>{deleting.value ? 'Deleting…' : 'Delete'}</span>
                </button>
                {deleteError.value && (
                  <span role="alert" class="text-xs text-red-400">
                    {deleteError.value}
                  </span>
                )}
              </>
            )}
            <div class="mx-1 h-6 w-px bg-gray-800"></div>
            <a
              class="flex h-9 w-9 items-center justify-center bg-gray-950 text-gray-300 transition-all hover:border-gray-700 hover:text-white"
              href="/docs/addons/what-are-addons/"
              target="_blank"
              aria-label="Add-on documentation"
              title="Add-on documentation"
              rel="noreferrer"
            >
              <BookOpen size={16} />
            </a>
          </div>
        </header>

        {!validName.value && (
          <p id="portal-name-hint" role="alert" class="text-sm text-amber-300">
            Enter a portal ID up to 251 bytes using letters, numbers, dots,
            underscores or dashes. The first character cannot be a dot.
          </p>
        )}

        {generatorError.value && (
          <p role="alert" class="text-sm text-amber-300">
            {generatorError.value}{' '}
            <button
              type="button"
              class="underline"
              onClick$={() =>
                (store.activeTab = invalidGeneratorTarget(
                  store.generator,
                  store.targetWorld
                )
                  ? 'settings'
                  : 'addons')
              }
            >
              Check world settings
            </button>
          </p>
        )}

        {exit.value.invalid && (
          <p role="alert" class="text-sm text-amber-300">
            The fixed exit size is outside the frame limits.{' '}
            <button
              type="button"
              class="underline"
              onClick$={() => (store.activeTab = 'settings')}
            >
              Check exit settings
            </button>
          </p>
        )}

        {saved.value && (
          <p role="status" class="text-sm text-amber-300">
            <a
              href={savedEditorUrl(saved.value.id, store.activeTab)}
              target="_blank"
              rel="noreferrer"
              class="underline"
            >
              View saved portal #{saved.value.id}
            </a>{' '}
            in a new tab. Newer edits are still here. Choose Update to save
            them.
          </p>
        )}

        {(unreadable || saveError.value) && (
          <p role="alert" class="text-sm text-red-400">
            {unreadable
              ? 'This saved design could not be read. Saving is disabled to protect the original.'
              : saveError.value}
          </p>
        )}

        <main class="grid grid-cols-1 items-start gap-8 lg:grid-cols-12">
          {/* LEFT PANEL */}
          <aside class="flex h-[600px] flex-col overflow-hidden p-0 lg:col-span-4 lg:h-[700px]">
            <div class="p-3">
              <ButtonContainer
                role="group"
                aria-label="Editor section"
                class="[&>button]:lum-btn-p-1! [&>button]:justify-center"
              >
                <button
                  class={{ 'lum-grad-bg-blue!': store.activeTab === 'design' }}
                  aria-pressed={store.activeTab === 'design'}
                  onClick$={() => (store.activeTab = 'design')}
                >
                  <Palette size={14} />
                  Design
                </button>
                <button
                  class={{
                    'lum-grad-bg-blue!': store.activeTab === 'particles',
                  }}
                  aria-pressed={store.activeTab === 'particles'}
                  onClick$={() => (store.activeTab = 'particles')}
                >
                  <Sparkles size={14} />
                  Particles
                </button>
                <button
                  class={{
                    'lum-grad-bg-blue!': store.activeTab === 'settings',
                  }}
                  aria-pressed={store.activeTab === 'settings'}
                  onClick$={() => (store.activeTab = 'settings')}
                >
                  <Sliders size={14} />
                  Settings
                </button>
                <button
                  class={{ 'lum-grad-bg-blue!': store.activeTab === 'addons' }}
                  aria-pressed={store.activeTab === 'addons'}
                  onClick$={() => (store.activeTab = 'addons')}
                >
                  <Puzzle size={14} />
                  Addons
                </button>
              </ButtonContainer>
            </div>

            <div class="flex flex-1 flex-col gap-4 overflow-y-auto p-4">
              {/* Design Tab */}
              {store.activeTab === 'design' && (
                <div class="flex flex-col gap-4">
                  <div class="flex flex-col gap-2">
                    <Accordion sectionName="frame" class="w-full">
                      <span class="flex items-center gap-2 text-xs font-bold text-gray-300">
                        <Boxes size={16} />
                        Frame Block
                      </span>
                    </Accordion>
                    {openItems.value.includes('frame') && (
                      <BlockPicker
                        id="frame-blocks"
                        label="frame blocks"
                        value={store.frameBlock}
                        filter={store.frameFilter}
                        onSelect$={(value) => {
                          store.frameBlock = value;
                        }}
                      />
                    )}
                  </div>

                  <div class="flex flex-col gap-2">
                    <Accordion sectionName="portal" class="w-full">
                      <span class="flex items-center gap-2 text-xs font-bold text-gray-300">
                        <Box size={16} />
                        Portal Inner Block
                      </span>
                    </Accordion>
                    {openItems.value.includes('portal') && (
                      <BlockPicker
                        id="portal-blocks"
                        label="inner blocks"
                        value={store.portalBlock}
                        filter={store.portalFilter}
                        onSelect$={(value) => {
                          store.portalBlock = value;
                        }}
                      />
                    )}
                  </div>

                  <div class="flex flex-col gap-2">
                    <Accordion sectionName="size" class="w-full">
                      <span class="flex items-center gap-2 text-xs font-bold text-gray-300">
                        <Maximize2 size={16} />
                        Dimensions
                      </span>
                    </Accordion>
                    {openItems.value.includes('size') && (
                      <div class="grid grid-cols-2 gap-4 p-2">
                        <Label for="portalWidth" label="Min width">
                          <EditorNumber
                            id="portalWidth"
                            min={3}
                            max={maxFrameSize}
                            value={store.width}
                            onValue$={(value) => {
                              store.width = value;
                            }}
                          />
                        </Label>
                        <Label for="portalHeight" label="Min height">
                          <EditorNumber
                            id="portalHeight"
                            min={3}
                            max={maxFrameSize}
                            value={store.height}
                            onValue$={(value) => {
                              store.height = value;
                            }}
                          />
                        </Label>
                        <Label for="maxWidth" label="Max width">
                          <EditorNumber
                            id="maxWidth"
                            min={exit.value.width.min}
                            max={maxFrameSize}
                            value={exit.value.width.max}
                            onValue$={(value) => {
                              store.maxWidth = value;
                            }}
                          />
                        </Label>
                        <Label for="maxHeight" label="Max height">
                          <EditorNumber
                            id="maxHeight"
                            min={exit.value.height.min}
                            max={maxFrameSize}
                            value={exit.value.height.max}
                            onValue$={(value) => {
                              store.maxHeight = value;
                            }}
                          />
                        </Label>
                        <p class="col-span-2 text-xs text-gray-400">
                          Preview shows the minimum frame. Count both edges.
                          {(exit.value.flat || exit.value.mixed) &&
                            ' Horizontal frames use width limits for both sides.'}
                        </p>
                        {(store.maxWidth !== null ||
                          store.maxHeight !== null) && (
                          <button
                            type="button"
                            class="col-span-2 text-xs text-gray-200 underline"
                            onClick$={() => {
                              store.maxWidth = store.maxHeight = null;
                            }}
                          >
                            Reset maximums
                          </button>
                        )}
                      </div>
                    )}
                  </div>
                </div>
              )}

              {/* Particles Tab */}
              {store.activeTab === 'particles' && (
                <div class="flex flex-col gap-3">
                  <div class="flex items-center gap-2">
                    <button
                      class="flex flex-1 cursor-pointer items-center justify-center gap-1.5 rounded-lg bg-gray-900 px-3 py-1.5 text-xs font-semibold text-gray-300 transition-all hover:bg-gray-800 hover:text-white"
                      onClick$={() => (store.showParticlePresetsModal = true)}
                    >
                      <Library size={14} />
                      Presets
                    </button>
                    <button
                      class="flex h-7 w-7 cursor-pointer items-center justify-center rounded-md border border-gray-800 bg-gray-950 text-gray-300 transition-all hover:border-gray-700 hover:text-white"
                      title="Add layer"
                      onClick$={() => (store.showAddParticleLayerModal = true)}
                    >
                      <Plus size={14} />
                    </button>
                  </div>

                  {store.particleLayers.length === 0 ? (
                    <div class="lum-card flex flex-col items-center justify-center gap-2 border-dashed p-8 text-center text-xs text-gray-500">
                      <Layers size={24} />
                      <p class="font-semibold">
                        No layers. Click Presets or + to start.
                      </p>
                    </div>
                  ) : (
                    store.particleLayers.map((layer) => {
                      const ShapeIcon =
                        ShapeIconComponents[layer.shape?.type || 'ring'] ||
                        Circle;
                      const isSelected =
                        layer.id === store.selectedParticleLayerId;
                      return (
                        <div
                          key={layer.id}
                          class={[
                            'lum-card flex items-center gap-1.5 p-2.5 transition-all duration-150',
                            isSelected ? 'border-gray-600 text-white' : '',
                            !layer.enabled ? 'opacity-50' : '',
                          ]}
                        >
                          <button
                            type="button"
                            class="flex h-7 w-7 shrink-0 cursor-pointer items-center justify-center rounded-lg border border-gray-800 bg-gray-950 text-gray-400 hover:border-gray-700 hover:text-gray-200"
                            title={layer.enabled ? 'Hide' : 'Show'}
                            aria-label={`${layer.enabled ? 'Hide' : 'Show'} ${layer.name}`}
                            onClick$={() =>
                              layer.id && toggleParticleLayer(layer.id)
                            }
                          >
                            {layer.enabled ? (
                              <Eye size={14} />
                            ) : (
                              <EyeOff size={14} />
                            )}
                          </button>
                          <button
                            type="button"
                            class="flex min-w-0 flex-1 cursor-pointer items-center gap-2 text-left"
                            aria-pressed={isSelected}
                            onClick$={() =>
                              (store.selectedParticleLayerId = layer.id || null)
                            }
                          >
                            <ShapeIcon
                              class="shrink-0 text-gray-400"
                              size={14}
                            />
                            <span class="truncate text-xs font-semibold text-gray-200">
                              {layer.name}
                            </span>
                          </button>
                          <button
                            type="button"
                            class="flex h-7 w-7 shrink-0 cursor-pointer items-center justify-center rounded-lg border border-gray-800 bg-gray-950 text-gray-400 hover:border-gray-700 hover:text-gray-200"
                            title="Duplicate layer"
                            aria-label={`Duplicate ${layer.name}`}
                            onClick$={() => {
                              if (!layer.id) return;
                              const id = duplicateLayer(
                                store.particleLayers,
                                layer.id
                              );
                              if (id) store.selectedParticleLayerId = id;
                            }}
                          >
                            <Copy size={14} />
                          </button>
                          <button
                            type="button"
                            class="flex h-7 w-7 shrink-0 cursor-pointer items-center justify-center rounded-lg border border-red-900/40 bg-red-950/30 text-red-400 transition-colors hover:border-red-700/60 hover:bg-red-900/50 hover:text-red-300"
                            title="Delete"
                            aria-label={`Delete ${layer.name}`}
                            onClick$={() =>
                              layer.id && deleteParticleLayer(layer.id)
                            }
                          >
                            <Trash2 size={14} />
                          </button>
                        </div>
                      );
                    })
                  )}

                  {selectedParticleLayer && (
                    <div class="lum-card flex flex-col gap-3 p-4">
                      <div class="border-b border-gray-800/60 pb-2 text-[11px] font-bold tracking-wider text-gray-400 uppercase">
                        {selectedParticleLayer.name}
                      </div>
                      <ButtonContainer
                        role="group"
                        aria-label="Particle type"
                        class="[&>button]:lum-btn-p-1! flex-wrap text-xs"
                      >
                        {particleTypes.map((type) => (
                          <button
                            key={type}
                            type="button"
                            class={{
                              'lum-grad-bg-blue!': particleType === type,
                            }}
                            aria-pressed={particleType === type}
                            onClick$={() =>
                              (selectedParticleLayer.particle.type = type)
                            }
                          >
                            {Utils.capitalize(type.toLowerCase())}
                          </button>
                        ))}
                      </ButtonContainer>
                      {!particleType ? (
                        <p class="text-xs text-amber-300" role="alert">
                          Choose a supported particle type to include this layer
                          in a pack.
                        </p>
                      ) : (
                        particleType !== 'DUST' && (
                          <p class="text-xs text-gray-400">
                            Color and size affect the preview only. Minecraft
                            controls this effect in game.
                          </p>
                        )
                      )}
                      <Label for="particleColor" label="Color">
                        <ColorPicker
                          id="particleColor"
                          value={particleHex}
                          onInput$={(newHex) => {
                            // Half-typed colors wait until they are complete.
                            if (!/^#([\da-f]{3}|[\da-f]{6})$/i.test(newHex))
                              return;
                            pickedHex.value = newHex;
                            selectedParticleLayer.particle.color =
                              Utils.hexToRgb(newHex);
                          }}
                        />
                      </Label>
                      <Label for="particleSize" label="Size">
                        <EditorNumber
                          id="particleSize"
                          min={0.1}
                          max={5.0}
                          step={0.1}
                          value={selectedParticleLayer.particle?.size || 1.0}
                          onValue$={(value) => {
                            selectedParticleLayer.particle.size = value;
                          }}
                        />
                      </Label>
                      {selectedParticleLayer.shape?.params && (
                        <div class="flex flex-col gap-3">
                          <div class="border-b border-gray-800/60 pb-1 text-[11px] font-bold tracking-wider text-gray-400 uppercase">
                            {Utils.capitalize(selectedParticleLayer.shape.type)}{' '}
                            Parameters
                          </div>
                          {Object.keys(selectedParticleLayer.shape.params).map(
                            (key) => {
                              const val =
                                selectedParticleLayer.shape.params[key];
                              const label = ShapeParamLabels[key] || key;
                              const range = ShapeParamRanges[key] || {
                                min: 0,
                                max: 10,
                                step: 0.1,
                              };
                              if (typeof val !== 'number') return null;
                              return (
                                <Label
                                  key={key}
                                  for={`param-${key}`}
                                  label={label}
                                >
                                  <EditorNumber
                                    id={`param-${key}`}
                                    min={range.min}
                                    max={range.max}
                                    step={range.step}
                                    value={val}
                                    onValue$={(value) => {
                                      selectedParticleLayer.shape.params[key] =
                                        value;
                                    }}
                                  />
                                </Label>
                              );
                            }
                          )}
                        </div>
                      )}
                      <ParticleTransform
                        key={selectedParticleLayer.id}
                        layer={selectedParticleLayer}
                      />
                    </div>
                  )}
                  <section
                    class="lum-card flex flex-col gap-3 p-4"
                    aria-labelledby="export-particles"
                  >
                    <h2 id="export-particles" class="text-sm font-semibold">
                      Particle snapshot
                    </h2>
                    <p class="text-xs leading-relaxed text-gray-400">
                      The Particles add-on repeats one frame of visible points.
                      Dust keeps its color and size. Flames and enchantments use
                      Minecraft’s appearance.
                    </p>
                    <div class="flex flex-wrap gap-2">
                      <button
                        type="button"
                        class="lum-btn text-xs"
                        disabled={!canPreviewParticles}
                        onClick$={() => (paused.value = !paused.value)}
                      >
                        {paused.value ? (
                          <Play size={15} />
                        ) : (
                          <Pause size={15} />
                        )}
                        {paused.value ? 'Resume preview' : 'Pause preview'}
                      </button>
                      {paused.value && (
                        <button
                          type="button"
                          class="lum-btn text-xs"
                          disabled={!canPreviewParticles}
                          onClick$={() => preview.value?.step()}
                        >
                          <StepForward size={15} /> Step 1 tick
                        </button>
                      )}
                    </div>
                    <Label for="particleFreq" label="Burst interval (ticks)">
                      <EditorNumber
                        id="particleFreq"
                        min={1}
                        max={40}
                        value={store.particleFreq}
                        onValue$={(value) => {
                          store.particleFreq = value;
                        }}
                      />
                    </Label>
                    <button
                      type="button"
                      class="lum-btn text-xs"
                      onClick$={exportParticles}
                      disabled={!canPreviewParticles || !!generatorError.value}
                    >
                      <Download size={15} /> Download portal and pack (.zip)
                    </button>
                    <a
                      class="text-xs underline"
                      href="/docs/addons/premium-addons/particles-addon/#particles-editor"
                      target="_blank"
                      rel="noopener noreferrer"
                    >
                      Install the pack and linked portal
                    </a>
                    {packNotice.value && (
                      <p
                        role="status"
                        class="text-xs break-words text-emerald-300"
                      >
                        {packNotice.value}
                      </p>
                    )}
                    {packError.value && (
                      <p role="alert" class="text-xs text-red-400">
                        {packError.value}
                      </p>
                    )}
                  </section>
                </div>
              )}

              {/* Settings Tab */}
              {store.activeTab === 'settings' && (
                <div class="flex flex-col gap-4">
                  <div class="lum-card flex flex-col gap-3 p-4">
                    <div class="border-b border-gray-800/60 pb-2 text-[11px] font-bold tracking-wider text-gray-400 uppercase">
                      Portal Settings
                    </div>
                    <div class="flex items-center justify-between gap-2">
                      <label
                        for="portalEnabled"
                        class="text-xs font-semibold text-gray-300"
                      >
                        Enable Portal on Server
                      </label>
                      <Toggle
                        id="portalEnabled"
                        checked={store.portalEnabled}
                        onChange$={(_, el) => {
                          store.portalEnabled = el.checked;
                        }}
                      />
                    </div>
                    <Label for="targetDimension" label="Target Dimension">
                      <input
                        id="targetDimension"
                        type="text"
                        class="lum-input w-full"
                        value={store.targetWorld}
                        aria-invalid={invalidGeneratorTarget(
                          store.generator,
                          store.targetWorld
                        )}
                        onInput$={(e) => {
                          store.targetWorld = (
                            e.target as HTMLInputElement
                          ).value;
                        }}
                        spellcheck={false}
                      />
                    </Label>
                    {store.allowedWorlds === null ? (
                      <p class="text-xs text-amber-300">
                        Source worlds are preserved as imported. Check
                        Options.AllowedWorlds in the original file to edit the
                        list.
                      </p>
                    ) : (
                      <div class="flex flex-col gap-1">
                        <label
                          for="source-worlds"
                          class="text-xs font-semibold"
                        >
                          Allowed source worlds
                        </label>
                        <textarea
                          id="source-worlds"
                          class="lum-input min-h-20 w-full resize-y font-mono text-xs"
                          value={store.allowedWorlds}
                          aria-describedby="source-worlds-help source-worlds-status"
                          onInput$={(_, input) => {
                            store.allowedWorlds = input.value;
                          }}
                          placeholder="All worlds"
                          spellcheck={false}
                        />
                        <p
                          id="source-worlds-help"
                          class="text-xs text-gray-400"
                        >
                          Enter one world per line. To exclude a world, enter{' '}
                          <code>all</code> on one line and{' '}
                          <code>!world_nether</code> on the next.
                        </p>
                        <p
                          role="status"
                          id="source-worlds-status"
                          class={
                            worldHint.value
                              ? 'text-xs text-gray-300'
                              : 'text-xs text-amber-300'
                          }
                        >
                          {worldHint.value ??
                            'No source worlds are allowed. Add a world name or all to enable ignition.'}
                        </p>
                      </div>
                    )}
                    <Label for="lighterMat" label="Lighter Item">
                      <input
                        id="lighterMat"
                        type="text"
                        class="lum-input w-full"
                        value={store.lighterBlock}
                        onInput$={(e) => {
                          store.lighterBlock = (
                            e.target as HTMLInputElement
                          ).value;
                        }}
                        spellcheck={false}
                      />
                    </Label>
                    <Label for="teleportDelay" label="Teleport Delay (s)">
                      <EditorNumber
                        id="teleportDelay"
                        min={0}
                        max={30}
                        value={store.teleportDelay}
                        onValue$={(value) => {
                          store.teleportDelay = value;
                        }}
                      />
                    </Label>
                  </div>
                  <EntityTravelPanel rule={store.entityTravel} />
                  <div class="lum-card flex flex-col gap-3 p-4">
                    <div class="border-b border-gray-800/60 pb-2 text-[11px] font-bold tracking-wider text-gray-400 uppercase">
                      Lighting, particles &amp; exit
                    </div>
                    <Label for="lightLevel" label="Light level (0–15)">
                      <EditorNumber
                        id="lightLevel"
                        min={0}
                        max={15}
                        value={store.lightLevel}
                        onValue$={(value) => {
                          store.lightLevel = value;
                        }}
                      />
                    </Label>
                    <p class="text-xs text-gray-400">
                      Use 0 for no light. The server must have portal lighting
                      enabled.
                    </p>
                    <div class="flex items-center justify-between gap-2">
                      <label
                        for="enableParticles"
                        class="text-xs font-semibold text-gray-300"
                      >
                        Enable Particles
                      </label>
                      <Toggle
                        id="enableParticles"
                        checked={store.enableParticles}
                        onChange$={(e, el) => {
                          store.enableParticles = el.checked;
                        }}
                      />
                    </div>
                    <div class="flex items-center justify-between gap-2">
                      <label
                        for="exitPortalEnable"
                        class="text-xs font-semibold text-gray-300"
                      >
                        Auto-Build Exit Portal
                      </label>
                      <Toggle
                        id="exitPortalEnable"
                        checked={store.exitPortalEnable}
                        onChange$={(e, el) => {
                          store.exitPortalEnable = el.checked;
                        }}
                      />
                    </div>
                    {store.exitPortalEnable && (
                      <>
                        <p class="text-xs text-gray-400">
                          Unfixed sides match the entrance. Count both frame
                          edges.
                          {(exit.value.flat || exit.value.mixed) &&
                            ' Horizontal exits use fixed width for both sides.'}
                        </p>
                        <ExitDimension
                          side="width"
                          value={store.exitWidth}
                          range={exit.value.width}
                          onValue$={(value) => {
                            store.exitWidth = value;
                          }}
                        />
                        {!exit.value.flat && (
                          <ExitDimension
                            side="height"
                            value={store.exitHeight}
                            range={exit.value.height}
                            onValue$={(value) => {
                              store.exitHeight = value;
                            }}
                          />
                        )}
                      </>
                    )}
                  </div>
                </div>
              )}

              {/* Addons Tab */}
              {store.activeTab === 'addons' && (
                <div class="flex flex-col gap-3">
                  <div class="lum-card flex flex-col gap-2 p-4">
                    <h2 id="portal-orientation" class="text-sm font-bold">
                      Portal orientation
                    </h2>
                    {exit.value.canEditOrientation ? (
                      <>
                        <ButtonContainer
                          role="group"
                          aria-labelledby="portal-orientation"
                          class="[&>button]:lum-btn-p-1! flex-wrap text-xs"
                        >
                          {(['vertical', 'horizontal', 'both'] as const).map(
                            (mode) => (
                              <button
                                type="button"
                                key={mode}
                                aria-pressed={store.orientation === mode}
                                class={{
                                  'lum-grad-bg-blue!':
                                    store.orientation === mode,
                                  capitalize: true,
                                }}
                                onClick$={() => (store.orientation = mode)}
                              >
                                {mode}
                              </button>
                            )
                          )}
                        </ButtonContainer>
                        <p class="text-xs leading-relaxed text-gray-400">
                          Horizontal and Both require the{' '}
                          <a
                            class="underline"
                            href="/docs/addons/free-addons/horizontal-portals-addon/"
                            target="_blank"
                            rel="noreferrer"
                          >
                            Horizontal Portals add-on
                          </a>
                          . Both allows upright and floor frames.
                        </p>
                      </>
                    ) : (
                      <p class="text-xs text-amber-300">
                        Check the Addon section in the original file before
                        changing orientation.
                      </p>
                    )}
                  </div>
                  <GeneratorPanel
                    rule={store.generator}
                    destination={store.targetWorld}
                    enabled={store.portalEnabled}
                  />
                  <PortalPermission rule={store.permission} />
                  <DaylightPanel rule={store.daylight} />
                  <WeatherPanel rule={store.weather} />
                  <div class="lum-card flex flex-col gap-2 p-4">
                    {store.messageOnUse === null ? (
                      <p class="text-xs text-amber-300">
                        The arrival message is preserved as imported. Check
                        Addon.MessageOnUse in the original file.
                      </p>
                    ) : (
                      <>
                        <label for="message-on-use" class="text-sm font-bold">
                          Message on use
                        </label>
                        <textarea
                          id="message-on-use"
                          class="lum-input min-h-16 w-full resize-y text-xs"
                          value={store.messageOnUse}
                          placeholder="&aWelcome to the workshop!"
                          aria-describedby="message-on-use-help"
                          onInput$={(_, input) => {
                            store.messageOnUse = input.value;
                          }}
                        />
                        <p
                          id="message-on-use-help"
                          class="text-xs leading-relaxed text-gray-400"
                        >
                          Install the{' '}
                          <a
                            class="underline"
                            href="/docs/addons/premium-addons/message-on-use-addon/"
                            target="_blank"
                            rel="noreferrer"
                          >
                            Message on use add-on
                          </a>{' '}
                          to show this after a successful use. Use &amp; for
                          colors or leave blank to disable.
                        </p>
                      </>
                    )}
                  </div>
                  <div class="px-1">
                    <h2 class="text-sm font-bold">Add-on checklist</h2>
                    <p class="text-xs text-gray-400">
                      These reminders stay in your project. Configure and
                      install each add-on separately.
                    </p>
                  </div>
                  {store.addons.length === 0 ? (
                    <div class="p-8 text-center text-xs text-gray-500">
                      No addons registered.
                    </div>
                  ) : (
                    store.addons.map((addon) => (
                      <div
                        key={addon.name}
                        class={
                          'lum-card flex flex-col gap-2 p-4 transition-all duration-150 ' +
                          (!addon.enabled ? 'opacity-75' : '')
                        }
                      >
                        <div class="flex items-center justify-between gap-2">
                          <label
                            for={'addon-' + addon.name}
                            class="text-xs font-bold text-gray-200"
                          >
                            {addon.name}
                          </label>
                          <Toggle
                            id={'addon-' + addon.name}
                            checked={addon.enabled}
                            onChange$={(e, el) => {
                              addon.enabled = el.checked;
                            }}
                          />
                        </div>
                        {addon.description && (
                          <p class="text-[11px] leading-relaxed text-gray-400">
                            {addon.description}
                          </p>
                        )}
                      </div>
                    ))
                  )}
                </div>
              )}
            </div>

            {/* Bottom Sidebar Config Preview */}
            <div class="flex flex-col gap-2 border-t border-gray-800/80 bg-gray-950/60 p-3">
              <div class="flex items-center justify-between">
                <div class="flex items-center gap-1.5 text-xs font-bold tracking-wider text-gray-300 uppercase">
                  <FileText size={14} class="text-emerald-400" />
                  <span>Config Preview</span>
                </div>
                <div class="flex items-center gap-1.5">
                  <button
                    class="flex h-6 cursor-pointer items-center gap-1 rounded bg-gray-900 px-2 text-[11px] font-semibold text-gray-300 transition-colors hover:bg-gray-800 hover:text-white"
                    title="Copy YAML"
                    disabled={
                      store.copyStatus === 'pending' || !!generatorError.value
                    }
                    onClick$={copyYaml}
                  >
                    {store.copyStatus === 'copied' ? (
                      <Check size={12} class="text-emerald-400" />
                    ) : (
                      <Clipboard size={12} />
                    )}
                    <span>
                      {store.copyStatus === 'copied' ? 'Copied' : 'Copy'}
                    </span>
                  </button>
                  <button
                    class="flex h-6 cursor-pointer items-center gap-1 rounded bg-gray-900 px-2 text-[11px] font-semibold text-gray-300 transition-colors hover:bg-gray-800 hover:text-white"
                    title="Download YAML"
                    aria-label="Download portal YAML"
                    disabled={!canExport.value}
                    onClick$={() => void downloadYaml()}
                  >
                    <Download size={12} />
                    <span>Download</span>
                  </button>
                </div>
              </div>
              <pre class="max-h-36 overflow-x-auto overflow-y-auto rounded-lg border border-gray-800/80 bg-black/80 p-2.5 font-mono text-[11px] leading-relaxed whitespace-pre text-emerald-400 select-all">
                {store.configYaml || (void generateYaml(), store.configYaml)}
              </pre>
            </div>
          </aside>

          {/* CENTER PANEL: 3D Viewport */}
          <div class="flex flex-col gap-4 lg:col-span-8">
            <div class="lum-card relative flex h-[500px] w-full flex-col justify-between overflow-hidden p-0 lg:h-[700px]">
              <canvas
                key={canvasAttempt.value}
                ref={canvasRef}
                id="viewport"
                class="block h-full w-full flex-1 bg-black"
                style={{ imageRendering: 'pixelated' }}
              ></canvas>
              {previewUnavailable.value && (
                <div class="absolute inset-0 flex flex-col items-center justify-center gap-3 bg-gray-950 px-6 text-center">
                  <p
                    role="status"
                    class="max-w-sm text-sm leading-relaxed text-gray-300"
                  >
                    The 3D preview needs WebGL. You can still edit, save your
                    project and download YAML.
                  </p>
                  <button
                    type="button"
                    class="lum-btn text-xs"
                    onClick$={() => canvasAttempt.value++}
                  >
                    <RotateCw size={14} /> Retry preview
                  </button>
                </div>
              )}
              <div class="absolute top-4 right-4 left-4 z-10 flex flex-wrap items-center gap-2">
                <span class="rounded-lg border border-gray-800/80 bg-black/60 px-2.5 py-1 text-[10px] font-bold tracking-wider text-gray-300 uppercase backdrop-blur-sm">
                  {horizontal.value ? 'Floor' : 'Upright'} · {store.width} ×{' '}
                  {previewHeight.value} blocks
                </span>
                {store.orientation === 'both' && (
                  <button
                    type="button"
                    class="lum-btn bg-black/70 text-xs"
                    disabled={!viewport.value}
                    onClick$={() => (previewFloor.value = !previewFloor.value)}
                  >
                    {horizontal.value ? 'Preview upright' : 'Preview floor'}
                  </button>
                )}
                {!store.portalEnabled && (
                  <button
                    type="button"
                    class="cursor-pointer rounded-lg border border-amber-800/70 bg-black/80 px-2.5 py-1 text-xs font-semibold text-amber-300 hover:underline"
                    onClick$={() => (store.activeTab = 'settings')}
                  >
                    Disabled on server
                  </button>
                )}
                {store.activeTab === 'particles' && (
                  <span class="rounded-lg border border-purple-800/60 bg-purple-950/60 px-2.5 py-1 text-[10px] font-bold tracking-wider text-purple-300 uppercase backdrop-blur-sm">
                    {store.particleLayers.filter((l) => l.enabled).length}{' '}
                    particle layers
                  </span>
                )}
              </div>
              <div
                role="group"
                aria-label="Preview camera"
                class="absolute right-3 bottom-3 flex items-center gap-1 rounded-xl border border-gray-800/80 bg-black/80 p-1"
              >
                <button
                  type="button"
                  class="lum-btn text-xs"
                  disabled={!viewport.value}
                  aria-label="Zoom in"
                  onClick$={() => viewport.value?.zoomBy(-2)}
                >
                  <ZoomIn size={16} />
                </button>
                <button
                  type="button"
                  class="lum-btn text-xs"
                  disabled={!viewport.value}
                  aria-label="Zoom out"
                  onClick$={() => viewport.value?.zoomBy(2)}
                >
                  <ZoomOut size={16} />
                </button>
                <button
                  type="button"
                  class="lum-btn text-xs"
                  disabled={!viewport.value}
                  onClick$={() => viewport.value?.resetCamera()}
                >
                  <RotateCcw size={14} /> Reset view
                </button>
              </div>
            </div>
            <section
              class="lum-card flex flex-col gap-3 p-4"
              aria-labelledby="project-file-title"
            >
              <div class="flex flex-wrap items-center justify-between gap-3">
                <div class="flex min-w-48 flex-1 flex-col gap-1">
                  <h2 id="project-file-title" class="text-sm font-semibold">
                    Project file
                  </h2>
                  <p class="text-xs leading-relaxed text-gray-400">
                    Open a project or a server portal YAML file. Save as JSON to
                    keep editable particle layers. YAML imports keep settings
                    and pack links, and discard comments and formatting.
                  </p>
                </div>
                <div class="flex flex-wrap gap-2">
                  <button
                    type="button"
                    class="lum-btn text-xs"
                    onClick$={saveFile}
                    disabled={opening.value || !!generatorError.value}
                  >
                    <Download size={15} /> Save file
                  </button>
                  <label class="lum-btn relative cursor-pointer text-xs focus-within:ring-2 focus-within:ring-emerald-400">
                    <FolderOpen size={15} />{' '}
                    {opening.value ? 'Opening…' : 'Open file'}
                    <input
                      type="file"
                      class="sr-only"
                      accept=".json,.yml,.yaml,application/json,application/yaml,text/yaml"
                      disabled={busy.value}
                      onChange$={(_, input) => openFile(input)}
                    />
                  </label>
                </div>
              </div>
              {loaderSig.value.isOwner && (
                <p class="text-xs text-gray-400">
                  Opening a file changes this draft. Update saves the draft over{' '}
                  {loaderSig.value.portalName}.
                </p>
              )}
              {fileNotice.value && (
                <p role="status" class="text-xs break-words text-emerald-300">
                  {fileNotice.value}
                </p>
              )}
              {fileError.value && (
                <p role="alert" class="text-xs text-red-400">
                  {fileError.value}
                </p>
              )}
            </section>
          </div>
        </main>
      </div>

      {/* Particle Presets Modal */}
      {store.showParticlePresetsModal && (
        <div class="fixed inset-0 z-50 flex items-center justify-center bg-black/75 p-4 backdrop-blur-sm">
          <div class="flex w-full max-w-lg flex-col gap-4 overflow-hidden rounded-2xl border border-gray-800 bg-gray-950 p-5 shadow-2xl">
            <div class="flex items-center justify-between border-b border-gray-800/80 pb-3">
              <h3 class="text-xs font-bold tracking-wider text-gray-200 uppercase">
                Particle Presets
              </h3>
              <button
                class="flex h-7 w-7 cursor-pointer items-center justify-center rounded-lg text-gray-500 transition-colors hover:text-gray-300"
                onClick$={() => (store.showParticlePresetsModal = false)}
              >
                <X size={16} />
              </button>
            </div>
            <div class="max-h-[350px] overflow-y-auto p-1">
              <div class="grid grid-cols-1 gap-3 sm:grid-cols-2">
                {Object.keys(Presets.definitions).map((presetName) => {
                  const preset = Presets.definitions[presetName];
                  const IconComp = PresetIconComponents[preset.icon] || Circle;
                  return (
                    <div
                      key={presetName}
                      class="group flex cursor-pointer flex-col items-center justify-center gap-2 rounded-xl border border-gray-800/60 bg-gray-900/40 p-4 text-center transition-all duration-200 hover:-translate-y-0.5 hover:border-gray-700 hover:bg-gray-800/40 hover:shadow-lg"
                      onClick$={() => void applyPreset(presetName)}
                    >
                      <div
                        class="flex h-10 w-10 items-center justify-center rounded-lg bg-gray-950 text-gray-300 transition-transform group-hover:scale-110"
                        style={{ color: preset.accentColor }}
                      >
                        <IconComp size={20} />
                      </div>
                      <span class="text-xs font-bold text-gray-200">
                        {presetName}
                      </span>
                      <span class="line-clamp-2 text-[11px] text-gray-500">
                        {preset.description}
                      </span>
                    </div>
                  );
                })}
              </div>
            </div>
          </div>
        </div>
      )}

      {/* Add Particle Layer Modal */}
      {store.showAddParticleLayerModal && (
        <div class="fixed inset-0 z-50 flex items-center justify-center bg-black/75 p-4 backdrop-blur-sm">
          <div class="flex w-full max-w-md flex-col gap-4 overflow-hidden rounded-2xl border border-gray-800 bg-gray-950 p-5 shadow-2xl">
            <div class="flex items-center justify-between border-b border-gray-800/80 pb-3">
              <h3 class="text-xs font-bold tracking-wider text-gray-200 uppercase">
                Add Particle Layer
              </h3>
              <button
                class="flex h-7 w-7 cursor-pointer items-center justify-center rounded-lg text-gray-500 transition-colors hover:text-gray-300"
                onClick$={() => (store.showAddParticleLayerModal = false)}
              >
                <X size={16} />
              </button>
            </div>
            <div class="grid grid-cols-2 gap-3 sm:grid-cols-4">
              {(
                [
                  'ring',
                  'spiral',
                  'helix',
                  'vortex',
                  'rain',
                  'border',
                  'random',
                  'custom',
                ] as const
              ).map((type) => {
                const ShapeComp = ShapeIconComponents[type] || Circle;
                return (
                  <button
                    key={type}
                    class="group flex cursor-pointer flex-col items-center gap-1.5 rounded-xl border border-gray-800/60 bg-gray-900/40 p-3 text-center transition-all hover:border-gray-700 hover:bg-gray-800/40"
                    onClick$={() => void addParticleLayer(type)}
                  >
                    <ShapeComp size={20} />
                    <span class="text-[11px] font-semibold text-gray-300 capitalize">
                      {type}
                    </span>
                  </button>
                );
              })}
            </div>
          </div>
        </div>
      )}

      {/* Config Output Modal */}
      {store.showConfigModal && (
        <div class="fixed inset-0 z-50 flex items-center justify-center bg-black/75 p-4 backdrop-blur-sm">
          <div class="flex w-full max-w-xl flex-col gap-4 overflow-hidden rounded-2xl border border-gray-800 bg-gray-950 p-5 shadow-2xl">
            <div class="flex items-center justify-between border-b border-gray-800/80 pb-3">
              <div class="flex items-center gap-2 text-xs font-bold tracking-wider text-gray-200 uppercase">
                <FileText size={16} class="text-emerald-400" />
                <span>Portal Config Output</span>
              </div>
              <button
                class="flex h-7 w-7 cursor-pointer items-center justify-center rounded-lg text-gray-500 transition-colors hover:text-gray-300"
                aria-label="Close configuration preview"
                onClick$={() => {
                  store.copyStatus = 'ready';
                  store.showConfigModal = false;
                }}
              >
                <X size={16} />
              </button>
            </div>
            <div class="flex items-center justify-between gap-2">
              <span class="text-[11px] font-medium text-gray-400">
                Generated YAML configuration for{' '}
                {store.portalID || 'testPortal'}.yml
              </span>
              <div class="flex items-center gap-2">
                <button
                  class="flex h-8 cursor-pointer items-center gap-1.5 rounded-lg border border-gray-800 bg-gray-900 px-3 text-xs font-semibold text-gray-200 transition-all hover:border-gray-700 hover:bg-gray-800"
                  disabled={
                    store.copyStatus === 'pending' || !!generatorError.value
                  }
                  onClick$={copyYaml}
                >
                  {store.copyStatus === 'copied' ? (
                    <Check size={14} class="text-emerald-400" />
                  ) : (
                    <Clipboard size={14} />
                  )}
                  <span>
                    {store.copyStatus === 'copied' ? 'Copied!' : 'Copy'}
                  </span>
                </button>
                <button
                  class="flex h-8 cursor-pointer items-center gap-1.5 rounded-lg bg-emerald-600 px-3 text-xs font-bold text-white shadow-md transition-all hover:bg-emerald-500"
                  aria-label="Download portal YAML"
                  disabled={!canExport.value}
                  onClick$={() => void downloadYaml()}
                >
                  <Download size={14} />
                  <span>Download .yml</span>
                </button>
              </div>
            </div>
            {store.copyStatus === 'manual' && (
              <p role="status" class="text-sm text-amber-200">
                Automatic copy is unavailable. Copy the selected YAML with
                Ctrl+C or ⌘C, use your device’s Copy action, or download the
                file.
              </p>
            )}
            <textarea
              ref={yamlOutput}
              readOnly
              aria-label="Generated portal YAML"
              wrap="off"
              class="lum-card h-80 max-h-[50vh] resize-y overflow-auto rounded-xl border border-gray-800 bg-gray-950 p-4 font-mono text-xs leading-relaxed text-emerald-400 focus:ring-2 focus:ring-emerald-400"
              value={store.configYaml}
            />
          </div>
        </div>
      )}
    </section>
  );
});
