import { isSection } from '../../util/portalSettings';

type Data = Record<string, unknown>;

// Portal YAML nests these fields. Older saved designs also use Addon.Name
// sections and Addon.Name.Field keys. Keep each untouched setting in place.
function group(data: Data, name: string) {
  if (data.Addon !== undefined && !isSection(data.Addon)) return null;
  const root: Data = data.Addon ?? {};
  const section = 'Addon.' + name;
  const flat = Object.hasOwn(data, section);
  const values = flat ? data[section] : root[name];
  if (values !== undefined && !isSection(values)) return null;
  if (flat && Object.hasOwn(root, name)) return null;
  const fields: Data = values ?? {};

  function read(key: string): unknown {
    const path = section + '.' + key;
    const local = name + '.' + key;
    if (Object.hasOwn(data, path) && data[path] !== 'skip') return data[path];
    if (Object.hasOwn(root, local)) return root[local];
    return fields[key];
  }

  function update(changes: Data): Data {
    if (!Object.keys(changes).length) return data;
    const updated = { ...data };
    const addon = { ...root };
    // Store edited leaves inside a section, so even literal text such as
    // "skip" survives the legacy top-level placeholder used by the exporter.
    for (const key of Object.keys(changes)) {
      delete updated[section + '.' + key];
      delete addon[name + '.' + key];
    }
    const edited = { ...fields, ...changes };
    if (flat) updated[section] = edited;
    else addon[name] = edited;
    if (!flat || data.Addon !== undefined) updated.Addon = addon;
    return updated;
  }
  return { read, update };
}

function permissionName(node: string) {
  const name = node.trim();
  return name.toLowerCase() === 'none' ? '' : name;
}

function parsePermission(permission: NonNullable<ReturnType<typeof group>>) {
  const node = permission.read('Node');
  const message = permission.read('DenyMessage');
  if (
    (node !== undefined &&
      (typeof node !== 'string' || !node.trim() || /[\r\n]/.test(node))) ||
    (message !== undefined && typeof message !== 'string')
  )
    return null;
  return {
    node: permissionName(node ?? ''),
    denyMessage: message ?? 'You have no permission to use this portal.',
  };
}

function permissionSettings(data: Data) {
  const permission = group(data, 'Permission');
  return permission && parsePermission(permission);
}

export type PermissionSettings = ReturnType<typeof permissionSettings>;

function editPermission(data: Data, current: PermissionSettings) {
  const permission = group(data, 'Permission');
  if (!permission || !current) return data;
  const before = parsePermission(permission);
  if (!before) return data;
  const changes: Data = {};
  const name = permissionName(current.node);
  if (name !== before.node) changes.Node = name || 'none';
  if (current.denyMessage !== before.denyMessage)
    changes.DenyMessage = current.denyMessage;
  return permission.update(changes);
}

function normalizeMessage(message: string) {
  return !message.trim() || message.trim().toLowerCase() === 'none'
    ? ''
    : message;
}

function messageOnUse(data: Data) {
  if (data.Addon !== undefined && !isSection(data.Addon)) return null;
  const flat = data['Addon.MessageOnUse'];
  const value =
    flat === undefined || flat === 'skip' ? data.Addon?.MessageOnUse : flat;
  if (value === undefined) return '';
  return typeof value === 'string' ? normalizeMessage(value) : null;
}

function editMessage(data: Data, message: string | null) {
  const before = messageOnUse(data);
  if (before === null || message === null) return data;
  const after = normalizeMessage(message);
  if (after === before) return data;
  const updated = { ...data };
  delete updated['Addon.MessageOnUse'];
  updated.Addon = {
    ...(isSection(data.Addon) ? data.Addon : {}),
    MessageOnUse: after || 'none',
  };
  return updated;
}

export function addonFields(data: Data = {}) {
  return {
    permission: permissionSettings(data),
    messageOnUse: messageOnUse(data),
  };
}

export function editAddons(data: Data, store: ReturnType<typeof addonFields>) {
  const withPermission = editPermission(data, store.permission);
  return editMessage(withPermission, store.messageOnUse);
}
