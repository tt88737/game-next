-- 修复 game_category 默认图标路径指向不存在的 /assets/categories/*.png 的问题（改为现有 SVG 静态资源）
UPDATE game_category SET icon_url = '/assets/games/crash.svg' WHERE category_code = 'CRASH' AND icon_url = '/assets/categories/crash.png';
UPDATE game_category SET icon_url = '/assets/games/fortune-tiger.svg' WHERE category_code = 'SLOT' AND icon_url = '/assets/categories/slot.png';
UPDATE game_category SET icon_url = '/assets/games/mines.svg' WHERE category_code = 'MINES' AND icon_url = '/assets/categories/mines.png';
UPDATE game_category SET icon_url = '/assets/games/mega-fishing.svg' WHERE category_code = 'FISHING' AND icon_url = '/assets/categories/fishing.png';
UPDATE game_category SET icon_url = '/assets/mall/cash-treasure.svg' WHERE category_code = 'LOTTERY' AND icon_url = '/assets/categories/lottery.png';
