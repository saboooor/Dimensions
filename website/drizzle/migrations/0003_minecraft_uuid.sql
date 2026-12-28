-- Keep the expression intact. Drizzle Kit splits the arguments to replace() into columns.
CREATE INDEX `user_minecraft_uuid` ON `user` (replace(lower("minecraftAccount"), '-', ''));
