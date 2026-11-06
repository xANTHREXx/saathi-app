-- "I'm on it" from the live page: who said so, and when. Her phone stops the follow-up texts once there is one.
-- Gone with the share itself (the hourly cleanup deletes the row).
alter table public.live_shares add column acks jsonb not null default '[]'::jsonb;
