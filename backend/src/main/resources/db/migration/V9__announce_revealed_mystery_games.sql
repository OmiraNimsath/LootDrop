-- Up to v1.0.0 every OTHERS offer counted as a "mystery game" teaser, and was marked announced
-- without an alert. Epic reveals a mystery game by renaming that same offer, so the revealed game
-- (Skull and Bones Deluxe Edition, free from 10 Dec 2026) was never announced.
--
-- Clearing the mark lets the next read of the feed announce the games revealed so far. Teasers
-- are still skipped, and a promotion that has ended is never announced, so nothing old goes out.
UPDATE epic_free_game SET announced_at = NULL WHERE offer_type = 'OTHERS';
