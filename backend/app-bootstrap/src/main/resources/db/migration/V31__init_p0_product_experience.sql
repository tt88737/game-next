-- Spec 34: P0 产品体验重塑（去测试公告、补齐Banner与游戏本地封面图）

-- 1. 清理历史测试验收公告，保留正式公告
UPDATE sys_notice
SET status = 0
WHERE title LIKE '%Phase%' OR title LIKE '%验收%' OR title LIKE '%测试%';

-- 2. 补齐三方游戏本地高清 SVG 封面路径
UPDATE game_third_catalog SET cover_url = '/assets/games/aviator.svg' WHERE game_code = 'AVIATOR';
UPDATE game_third_catalog SET cover_url = '/assets/games/fortune-tiger.svg' WHERE game_code = 'FORTUNE_TIGER';
UPDATE game_third_catalog SET cover_url = '/assets/games/mines.svg' WHERE game_code = 'MINES';
UPDATE game_third_catalog SET cover_url = '/assets/games/crash.svg' WHERE game_code = 'CRASH';
UPDATE game_third_catalog SET cover_url = '/assets/games/fortune-ox.svg' WHERE game_code = 'FORTUNE_OX';
UPDATE game_third_catalog SET cover_url = '/assets/games/mega-fishing.svg' WHERE game_code = 'MEGA_FISHING';

-- 3. 补齐首页 Banner 本地高清 SVG 封面（若存在默认Banner）
UPDATE ops_banner SET image_url = '/assets/banners/welcome.svg' WHERE id = 1 AND (image_url = '' OR image_url LIKE '/assets/%' OR image_url LIKE 'http%example%');
UPDATE ops_banner SET image_url = '/assets/banners/vip-bonus.svg' WHERE id = 2 AND (image_url = '' OR image_url LIKE '/assets/%' OR image_url LIKE 'http%example%');
