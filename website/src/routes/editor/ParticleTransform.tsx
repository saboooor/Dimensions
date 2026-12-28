import { component$ } from '@qwik.dev/core';
import { Label, Toggle } from '@luminescent/ui-qwik';
import { EditorNumber } from './EditorNumber';
import { maxFrameSize } from './frameSize';
import type { LayerData } from './lib/types';
import { canRotate } from './particlePreview';

const offsets = { x: 'Right', y: 'Up', z: 'Out' };

export const ParticleTransform = component$<{ layer: LayerData }>(
  ({ layer }) => (
    <section aria-labelledby="particle-position" class="flex flex-col gap-3">
      <div class="flex flex-wrap items-center justify-between gap-2 border-b border-gray-800/60 pb-1">
        <h3
          id="particle-position"
          class="text-[11px] font-bold tracking-wider text-gray-400 uppercase"
        >
          Position in blocks
        </h3>
        <button
          type="button"
          class="lum-btn lum-btn-p-1 text-xs"
          disabled={!layer.position.x && !layer.position.y && !layer.position.z}
          onClick$={() => {
            layer.position = { x: 0, y: 0, z: 0 };
          }}
        >
          Center layer
        </button>
      </div>
      {(['x', 'y', 'z'] as const).map((axis) => (
        <Label key={axis} for={'particle-' + axis} label={offsets[axis]}>
          <EditorNumber
            id={'particle-' + axis}
            min={-maxFrameSize}
            max={maxFrameSize}
            step={0.1}
            value={layer.position[axis]}
            onValue$={(value) => {
              layer.position[axis] = value;
            }}
          />
        </Label>
      ))}
      <p class="text-xs text-gray-400">
        Offsets follow the frame. On a floor portal, Up points north and Out
        points toward the sky.
      </p>
      <div class="flex items-center justify-between gap-2">
        <label for="particleFloat" class="text-xs font-semibold text-gray-300">
          Float
        </label>
        <Toggle
          id="particleFloat"
          checked={layer.animation.float}
          onChange$={(_, input) => {
            layer.animation.float = input.checked;
          }}
        />
      </div>
      {canRotate(layer.shape.type) && (
        <>
          <div class="flex items-center justify-between gap-2">
            <label
              for="particleRotate"
              class="text-xs font-semibold text-gray-300"
            >
              Add rotation
            </label>
            <Toggle
              id="particleRotate"
              checked={layer.animation.rotate}
              onChange$={(_, input) => {
                layer.animation.rotate = input.checked;
              }}
            />
          </div>
          {layer.animation.rotate && (
            <Label for="particleRotationSpeed" label="Rotation (rad/s)">
              <EditorNumber
                id="particleRotationSpeed"
                min={-10}
                max={10}
                step={0.1}
                value={layer.animation.rotateSpeed}
                onValue$={(value) => {
                  layer.animation.rotateSpeed = value;
                }}
              />
            </Label>
          )}
        </>
      )}
      <p class="text-xs text-gray-400">
        Motion affects the preview. The particle pack repeats one snapshot.
      </p>
    </section>
  )
);
