import { strToU8, zipSync } from 'fflate';
import { expandPortalSettings } from '../../util/portalSettings';
import type { ParticleConfig, ParticleFrame } from './lib/types';
import { serverParticleType } from './layers';
import { YamlConverter } from './lib/yaml';
import { validPortalName } from './project';

export class ParticlePackError extends Error {}

function format(value: number) {
  if (!Number.isFinite(value))
    throw new ParticlePackError('Check the particle positions and size.');
  return String(Number(value.toFixed(6)));
}

function particleCommand(particle: ParticleConfig) {
  switch (serverParticleType(particle.type)) {
    case 'FLAME':
      return { name: 'FLAME', options: '' };
    case 'ENCHANT':
      return { name: 'ENCHANT', options: '' };
    case 'DUST': {
      const { r, g, b } = particle.color;
      const rgb = [r, g, b];
      const size = format(particle.size);
      if (
        Number(size) <= 0 ||
        rgb.some((value) => !Number.isFinite(value) || value < 0 || value > 255)
      )
        throw new ParticlePackError('Check the dust color and size.');
      return {
        name: 'DUST',
        options: ` DustOptions(Color(${rgb.map(Math.round).join(',')}),${size})`,
      };
    }
    default:
      throw new ParticlePackError(
        'Use dust, flame or enchantment particles for this export.'
      );
  }
}

function playCommands(frame: ParticleFrame[]) {
  const play: string[] = [];
  for (const { particle, points } of frame) {
    if (play.length + points.length > 65536)
      throw new ParticlePackError(
        'Reduce particle density to at most 65,536 points per frame.'
      );
    const { name, options } = particleCommand(particle);
    for (const { x, y, z } of points) {
      const position = [x, y, z].map(format).join(' ');
      play.push(`playLocal ${name} ${position} 1 0 0 0${options}`);
    }
  }
  if (!play.length)
    throw new ParticlePackError(
      'Enable a layer and wait for the preview before exporting.'
    );
  return play;
}

// Link the exported copy only. Keep existing packs and other add-on settings intact.
function linkedPortal(data: Record<string, unknown>, pack: string) {
  const portal = expandPortalSettings(data);
  const addon = portal.Addon ?? {};
  if (typeof addon !== 'object' || Array.isArray(addon))
    throw new ParticlePackError(
      'Check the Addon section before linking this pack.'
    );
  const existing = 'Particles' in addon ? addon.Particles : [];
  if (
    !Array.isArray(existing) ||
    !existing.every((item) => typeof item === 'string')
  )
    throw new ParticlePackError(
      'Addon.Particles must be a list of pack names.'
    );
  portal.Addon = {
    ...addon,
    Particles: existing.includes(pack) ? existing : [...existing, pack],
  };
  return portal;
}

export function particleBundle(
  portalID: string,
  data: Record<string, unknown>,
  ticks: number,
  frame: ParticleFrame[]
) {
  const name = portalID + '-particles';
  if (!validPortalName(portalID) || !validPortalName(name))
    throw new ParticlePackError(
      'Enter a valid portal ID with room for the -particles suffix.'
    );
  if (!Number.isInteger(ticks) || ticks < 1 || ticks > 40)
    throw new ParticlePackError('Choose a burst interval of 1 to 40 ticks.');
  const play = playCommands(frame);
  const portal = linkedPortal(data, name);
  const pack = { start: ['frequency = ' + ticks], portal: { play } };
  const zip = zipSync({
    ['Portals/' + portalID + '.yml']: strToU8(YamlConverter.convert(portal)),
    ['ParticlePacks/' + name + '.yml']: strToU8(YamlConverter.convert(pack)),
  });
  const file = new File([new Uint8Array(zip)], name + '.zip', {
    type: 'application/zip',
  });
  return { file, count: play.length };
}
