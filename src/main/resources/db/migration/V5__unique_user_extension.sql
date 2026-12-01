-- =====================================================================
-- Softphone extensions: one extension per user.
-- Until now agents typed their extension at login, so several users may hold the same one.
-- Keep the extension for the oldest user that has it and clear it for the others; they get a
-- free extension automatically the next time they open the Agent Call Console.
-- =====================================================================
UPDATE app_user SET extension_no = NULLIF(TRIM(extension_no), '');

UPDATE app_user u
SET extension_no = NULL
WHERE u.extension_no IS NOT NULL
  AND EXISTS (SELECT 1 FROM app_user o WHERE o.extension_no = u.extension_no AND o.id < u.id);

CREATE UNIQUE INDEX ux_app_user_extension_no ON app_user (extension_no) WHERE extension_no IS NOT NULL;
