import { and, eq, or, sql } from 'drizzle-orm';
import {
  type AppDatabase,
  minecraftUuid,
  userPortals,
  users,
} from '../../../util/db';

function visible(rawUuid: string, viewerId?: string) {
  // A Minecraft UUID selects a linked account. Only its signed-in owner
  // can include private records in the download catalog.
  const uuid = rawUuid.replaceAll('-', '').toLowerCase();
  const own =
    viewerId && uuid
      ? and(
          eq(userPortals.maker, viewerId),
          eq(minecraftUuid(users.minecraftAccount), uuid)
        )
      : undefined;
  return or(eq(userPortals.public, 1), own);
}

const metadata = {
  id: userPortals.id,
  portalID: userPortals.portalID,
  creator: users.username,
  likes: sql<number>`case when json_valid(${userPortals.liked})
        then json_array_length(${userPortals.liked}) else 0 end`,
};

export function listDownloads(
  db: AppDatabase,
  rawUuid: string,
  viewerId?: string,
  selected?: number
) {
  return db
    .select({ ...metadata, data: userPortals.data })
    .from(userPortals)
    .leftJoin(users, eq(users.id, userPortals.maker))
    .where(
      and(
        visible(rawUuid, viewerId),
        selected === undefined ? undefined : eq(userPortals.id, selected)
      )
    );
}

// Return only what a browser icon needs. A project's particle layers and add-on
// settings can be much larger than the entire list of icons.
export function listSummaries(
  db: AppDatabase,
  rawUuid: string,
  viewerId?: string
) {
  const saved = sql`case when json_valid(${userPortals.data}) then ${userPortals.data} end`;
  // The editor stores dotted keys. Legacy projects can have nested sections.
  const block = sql<unknown>`coalesce(
    nullif(json_extract(${saved}, '$.data."Portal.Frame.Material"'), 'skip'),
    json_extract(${saved}, '$.data."Portal.Frame".Material'),
    json_extract(${saved}, '$.data.Portal.Frame.Material')
  )`;
  return db
    .select({ ...metadata, block })
    .from(userPortals)
    .leftJoin(users, eq(users.id, userPortals.maker))
    .where(
      and(
        visible(rawUuid, viewerId),
        sql`json_type(${saved}, '$.data') = 'object' and exists (
        select 1 from json_each(${saved}, '$.data') as setting
        where (setting.type <> 'text' or setting.value <> 'skip')
          and instr('.' || setting.key || '.', '.__proto__.') = 0
          and instr('.' || setting.key || '.', '.constructor.') = 0
          and instr('.' || setting.key || '.', '.prototype.') = 0
      )`
      )
    );
}
