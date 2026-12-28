export function parsePortalId(raw: string | null) {
  if (raw === null) return 0;
  const id = Number(raw);
  return /^\d+$/.test(raw) && Number.isSafeInteger(id) && id > 0 ? id : null;
}
