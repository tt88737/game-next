-- V47: Batch 3 Wave 3 (Spec 53) - 高危配置快照 Diff 与回滚、海外合规与负责任博彩基线
-- 兼容 MySQL 8.0 与 H2 2.x（无 ADD COLUMN IF NOT EXISTS，时间统一使用 CURRENT_TIMESTAMP，预置数据幂等写入）

-- 1. sys_audit_log 扩展（target_id 已在 V8 存在，仅 MODIFY COLUMN 拓宽长度）
ALTER TABLE sys_audit_log MODIFY COLUMN target_id VARCHAR(128) NULL DEFAULT '';
ALTER TABLE sys_audit_log ADD COLUMN target_type VARCHAR(64) NULL;
ALTER TABLE sys_audit_log ADD COLUMN before_json TEXT NULL;
ALTER TABLE sys_audit_log ADD COLUMN after_json TEXT NULL;
ALTER TABLE sys_audit_log ADD COLUMN rollback_of_id BIGINT NULL;
CREATE INDEX idx_audit_target ON sys_audit_log (target_type, target_id);

-- 2. 动态多语言法律协议表
CREATE TABLE IF NOT EXISTS sys_legal_document (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    doc_type VARCHAR(32) NOT NULL,
    locale VARCHAR(16) NOT NULL,
    version VARCHAR(32) NOT NULL DEFAULT '1.0.0',
    title VARCHAR(160) NOT NULL,
    content_md TEXT NOT NULL,
    content_html TEXT NULL,
    require_reconsent TINYINT NOT NULL DEFAULT 0,
    published TINYINT NOT NULL DEFAULT 1,
    update_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_legal_doc_type_locale UNIQUE (doc_type, locale)
);

-- 3. 会员法律协议同意留痕表
CREATE TABLE IF NOT EXISTS member_legal_consent (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    doc_type VARCHAR(32) NOT NULL,
    version VARCHAR(32) NOT NULL,
    consent_ip VARCHAR(64) NOT NULL DEFAULT '',
    create_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_member_legal_consent UNIQUE (user_id, doc_type, version)
);
CREATE INDEX idx_member_legal_consent_user ON member_legal_consent (user_id, create_time);

-- 4. 会员负责任博彩限额与冷静期/自我排除表
CREATE TABLE IF NOT EXISTS member_responsible_gaming (
    user_id BIGINT PRIMARY KEY,
    daily_deposit_limit DECIMAL(18,4) NULL,
    weekly_deposit_limit DECIMAL(18,4) NULL,
    monthly_deposit_limit DECIMAL(18,4) NULL,
    daily_loss_limit DECIMAL(18,4) NULL,
    cooling_off_until TIMESTAMP NULL,
    self_excluded_until TIMESTAMP NULL,
    pending_limits_json TEXT NULL,
    update_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- 5. member_user 扩展 kyc_status
ALTER TABLE member_user ADD COLUMN kyc_status VARCHAR(16) NOT NULL DEFAULT 'UNSUBMITTED';

-- 6. 会员 KYC 实名认证提交表（仅存脱敏掩码与加盐哈希，严禁存明文证件号）
CREATE TABLE IF NOT EXISTS member_kyc_submission (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    real_name VARCHAR(120) NOT NULL,
    id_type VARCHAR(32) NOT NULL,
    id_number_masked VARCHAR(64) NOT NULL,
    id_number_hash VARCHAR(64) NOT NULL,
    front_image_url VARCHAR(512) NOT NULL,
    back_image_url VARCHAR(512) NOT NULL DEFAULT '',
    selfie_url VARCHAR(512) NOT NULL DEFAULT '',
    status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
    reject_reason VARCHAR(255) NOT NULL DEFAULT '',
    reviewer_id BIGINT NULL,
    review_time TIMESTAMP NULL,
    create_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_kyc_user_status ON member_kyc_submission (user_id, status);
CREATE INDEX idx_kyc_status_time ON member_kyc_submission (status, create_time);
CREATE INDEX idx_kyc_id_hash ON member_kyc_submission (id_number_hash);

-- 7. sys_config 幂等预置 5 项安全与合规开关（compliance_require_age_terms 默认 '0' 兼容存量注册测试）
INSERT INTO sys_config (config_key, config_name, config_value, config_group, remark, update_time)
SELECT 'admin_require_2fa_high_risk', '高危配置回滚强制校验管理员2FA', '0', 'security', '1-启用，0-关闭', CURRENT_TIMESTAMP
FROM (SELECT 1 AS dummy) t
WHERE NOT EXISTS (SELECT 1 FROM sys_config WHERE config_key = 'admin_require_2fa_high_risk');

INSERT INTO sys_config (config_key, config_name, config_value, config_group, remark, update_time)
SELECT 'compliance_require_age_terms', '注册强制确认年满18岁及同意协议', '0', 'compliance', '1-启用，0-关闭（默认0以兼容历史流程，上线可一键开启）', CURRENT_TIMESTAMP
FROM (SELECT 1 AS dummy) t
WHERE NOT EXISTS (SELECT 1 FROM sys_config WHERE config_key = 'compliance_require_age_terms');

INSERT INTO sys_config (config_key, config_name, config_value, config_group, remark, update_time)
SELECT 'compliance_enable_cookie_banner', 'H5显示Cookie隐私同意条', '1', 'compliance', '1-启用，0-关闭', CURRENT_TIMESTAMP
FROM (SELECT 1 AS dummy) t
WHERE NOT EXISTS (SELECT 1 FROM sys_config WHERE config_key = 'compliance_enable_cookie_banner');

INSERT INTO sys_config (config_key, config_name, config_value, config_group, remark, update_time)
SELECT 'compliance_enable_responsible_gaming', '启用负责任博彩自助限额与强拦截', '1', 'compliance', '1-启用，0-关闭', CURRENT_TIMESTAMP
FROM (SELECT 1 AS dummy) t
WHERE NOT EXISTS (SELECT 1 FROM sys_config WHERE config_key = 'compliance_enable_responsible_gaming');

INSERT INTO sys_config (config_key, config_name, config_value, config_group, remark, update_time)
SELECT 'compliance_require_kyc_for_withdraw', '提现强制要求KYC实名通过', '0', 'compliance', '1-启用，0-关闭', CURRENT_TIMESTAMP
FROM (SELECT 1 AS dummy) t
WHERE NOT EXISTS (SELECT 1 FROM sys_config WHERE config_key = 'compliance_require_kyc_for_withdraw');

-- 8. 幂等预置 4 类 × 5 语种 = 20 条基础法律协议
-- TERMS
INSERT INTO sys_legal_document (doc_type, locale, version, title, content_md, require_reconsent, published, update_time)
SELECT 'TERMS', 'zh-CN', '1.0.0', '服务条款', '# 服务条款\n\n1. 您必须年满 18 周岁（或当地法定博彩年龄）方可使用本平台。\n2. 账户仅限本人使用，禁止代投、套利与洗钱行为。\n3. 平台保留依法依规审核订单与风控限制的权利。', 0, 1, CURRENT_TIMESTAMP
FROM (SELECT 1 AS dummy) t
WHERE NOT EXISTS (SELECT 1 FROM sys_legal_document WHERE doc_type = 'TERMS' AND locale = 'zh-CN');

INSERT INTO sys_legal_document (doc_type, locale, version, title, content_md, require_reconsent, published, update_time)
SELECT 'TERMS', 'en-US', '1.0.0', 'Terms of Service', '# Terms of Service\n\n1. You must be at least 18 years old (or the legal gambling age in your jurisdiction).\n2. Accounts are strictly for personal use. Fraud, arbitrage, and money laundering are prohibited.\n3. The platform reserves the right to review transactions for compliance and risk control.', 0, 1, CURRENT_TIMESTAMP
FROM (SELECT 1 AS dummy) t
WHERE NOT EXISTS (SELECT 1 FROM sys_legal_document WHERE doc_type = 'TERMS' AND locale = 'en-US');

INSERT INTO sys_legal_document (doc_type, locale, version, title, content_md, require_reconsent, published, update_time)
SELECT 'TERMS', 'pt-BR', '1.0.0', 'Termos de Serviço', '# Termos de Serviço\n\n1. Você deve ter pelo menos 18 anos (ou a idade legal na sua jurisdição).\n2. A conta é de uso estritamente pessoal. Fraude, arbitragem e lavagem de dinheiro são proibidas.\n3. A plataforma reserva-se o direito de revisar transações para conformidade e risco.', 0, 1, CURRENT_TIMESTAMP
FROM (SELECT 1 AS dummy) t
WHERE NOT EXISTS (SELECT 1 FROM sys_legal_document WHERE doc_type = 'TERMS' AND locale = 'pt-BR');

INSERT INTO sys_legal_document (doc_type, locale, version, title, content_md, require_reconsent, published, update_time)
SELECT 'TERMS', 'vi-VN', '1.0.0', 'Điều khoản dịch vụ', '# Điều khoản dịch vụ\n\n1. Bạn phải đủ 18 tuổi trở lên (hoặc độ tuổi hợp pháp tại khu vực của bạn).\n2. Tài khoản chỉ dành cho cá nhân. Nghiêm cấm gian lận, trục lợi và rửa tiền.\n3. Nền tảng có quyền kiểm tra giao dịch để đảm bảo tuân thủ và quản lý rủi ro.', 0, 1, CURRENT_TIMESTAMP
FROM (SELECT 1 AS dummy) t
WHERE NOT EXISTS (SELECT 1 FROM sys_legal_document WHERE doc_type = 'TERMS' AND locale = 'vi-VN');

INSERT INTO sys_legal_document (doc_type, locale, version, title, content_md, require_reconsent, published, update_time)
SELECT 'TERMS', 'hi-IN', '1.0.0', 'सेवा की शर्तें', '# सेवा की शर्तें\n\n1. आपकी आयु कम से कम 18 वर्ष (या आपके क्षेत्राधिकार की कानूनी आयु) होनी चाहिए।\n2. खाता केवल व्यक्तिगत उपयोग के लिए है। धोखाधड़ी और मनी लॉन्ड्रिंग वर्जित है।\n3. प्लेटफ़ॉर्म अनुपालन और जोखिम नियंत्रण हेतु लेनदेन की समीक्षा का अधिकार सुरक्षित रखता है।', 0, 1, CURRENT_TIMESTAMP
FROM (SELECT 1 AS dummy) t
WHERE NOT EXISTS (SELECT 1 FROM sys_legal_document WHERE doc_type = 'TERMS' AND locale = 'hi-IN');

-- PRIVACY
INSERT INTO sys_legal_document (doc_type, locale, version, title, content_md, require_reconsent, published, update_time)
SELECT 'PRIVACY', 'zh-CN', '1.0.0', '隐私政策', '# 隐私政策\n\n1. 我们仅收集提供服务与合规风控所必需的信息。\n2. 身份证明与敏感字段采用不可逆哈希或脱敏方式保护。\n3. 除法律要求外，我们不会向无关第三方出售您的个人数据。', 0, 1, CURRENT_TIMESTAMP
FROM (SELECT 1 AS dummy) t
WHERE NOT EXISTS (SELECT 1 FROM sys_legal_document WHERE doc_type = 'PRIVACY' AND locale = 'zh-CN');

INSERT INTO sys_legal_document (doc_type, locale, version, title, content_md, require_reconsent, published, update_time)
SELECT 'PRIVACY', 'en-US', '1.0.0', 'Privacy Policy', '# Privacy Policy\n\n1. We only collect information necessary for service delivery and regulatory compliance.\n2. Sensitive identity data is protected via irreversible hashing and masking.\n3. We do not sell your personal data to unauthorized third parties.', 0, 1, CURRENT_TIMESTAMP
FROM (SELECT 1 AS dummy) t
WHERE NOT EXISTS (SELECT 1 FROM sys_legal_document WHERE doc_type = 'PRIVACY' AND locale = 'en-US');

INSERT INTO sys_legal_document (doc_type, locale, version, title, content_md, require_reconsent, published, update_time)
SELECT 'PRIVACY', 'pt-BR', '1.0.0', 'Política de Privacidade', '# Política de Privacidade\n\n1. Coletamos apenas dados necessários para operação e conformidade legal.\n2. Documentos sensíveis são protegidos por hash irreversível e mascaramento.\n3. Não vendemos seus dados pessoais a terceiros não autorizados.', 0, 1, CURRENT_TIMESTAMP
FROM (SELECT 1 AS dummy) t
WHERE NOT EXISTS (SELECT 1 FROM sys_legal_document WHERE doc_type = 'PRIVACY' AND locale = 'pt-BR');

INSERT INTO sys_legal_document (doc_type, locale, version, title, content_md, require_reconsent, published, update_time)
SELECT 'PRIVACY', 'vi-VN', '1.0.0', 'Chính sách bảo mật', '# Chính sách bảo mật\n\n1. Chúng tôi chỉ thu thập dữ liệu cần thiết để cung cấp dịch vụ và tuân thủ.\n2. Dữ liệu định danh nhạy cảm được bảo vệ bằng mã hóa băm và che giấu.\n3. Chúng tôi không bán thông tin cá nhân của bạn cho bên thứ ba.', 0, 1, CURRENT_TIMESTAMP
FROM (SELECT 1 AS dummy) t
WHERE NOT EXISTS (SELECT 1 FROM sys_legal_document WHERE doc_type = 'PRIVACY' AND locale = 'vi-VN');

INSERT INTO sys_legal_document (doc_type, locale, version, title, content_md, require_reconsent, published, update_time)
SELECT 'PRIVACY', 'hi-IN', '1.0.0', 'गोपनीयता नीति', '# गोपनीयता नीति\n\n1. हम केवल सेवा संचालन और अनुपालन हेतु आवश्यक जानकारी एकत्र करते हैं।\n2. संवेदनशील पहचान डेटा हैशिंग और मास्किंग द्वारा सुरक्षित रखा जाता है।\n3. हम आपका व्यक्तिगत डेटा अनधिकृत तृतीय पक्षों को नहीं बेचते।', 0, 1, CURRENT_TIMESTAMP
FROM (SELECT 1 AS dummy) t
WHERE NOT EXISTS (SELECT 1 FROM sys_legal_document WHERE doc_type = 'PRIVACY' AND locale = 'hi-IN');

-- RESPONSIBLE_GAMING
INSERT INTO sys_legal_document (doc_type, locale, version, title, content_md, require_reconsent, published, update_time)
SELECT 'RESPONSIBLE_GAMING', 'zh-CN', '1.0.0', '负责任博彩说明', '# 负责任博彩\n\n1. 娱乐应理性节制，请勿超出个人经济承受能力。\n2. 您可随时在账户中心设置每日/每周/每月充值限额、每日亏损限额、冷静期或自我排除。\n3. 限额收紧立即生效，放宽限额需等待 24 小时冷却期。', 0, 1, CURRENT_TIMESTAMP
FROM (SELECT 1 AS dummy) t
WHERE NOT EXISTS (SELECT 1 FROM sys_legal_document WHERE doc_type = 'RESPONSIBLE_GAMING' AND locale = 'zh-CN');

INSERT INTO sys_legal_document (doc_type, locale, version, title, content_md, require_reconsent, published, update_time)
SELECT 'RESPONSIBLE_GAMING', 'en-US', '1.0.0', 'Responsible Gaming', '# Responsible Gaming\n\n1. Play responsibly and never wager more than you can afford to lose.\n2. Set daily, weekly, or monthly deposit limits, loss limits, cooling-off periods, or self-exclusion anytime.\n3. Lowering limits takes effect immediately; raising limits requires a 24-hour waiting period.', 0, 1, CURRENT_TIMESTAMP
FROM (SELECT 1 AS dummy) t
WHERE NOT EXISTS (SELECT 1 FROM sys_legal_document WHERE doc_type = 'RESPONSIBLE_GAMING' AND locale = 'en-US');

INSERT INTO sys_legal_document (doc_type, locale, version, title, content_md, require_reconsent, published, update_time)
SELECT 'RESPONSIBLE_GAMING', 'pt-BR', '1.0.0', 'Jogo Responsável', '# Jogo Responsável\n\n1. Jogue com responsabilidade e nunca aposte mais do que pode perder.\n2. Defina limites de depósito, limite de perda diária, pausa ou autoexclusão a qualquer momento.\n3. Reduções têm efeito imediato; aumentos exigem espera de 24 horas.', 0, 1, CURRENT_TIMESTAMP
FROM (SELECT 1 AS dummy) t
WHERE NOT EXISTS (SELECT 1 FROM sys_legal_document WHERE doc_type = 'RESPONSIBLE_GAMING' AND locale = 'pt-BR');

INSERT INTO sys_legal_document (doc_type, locale, version, title, content_md, require_reconsent, published, update_time)
SELECT 'RESPONSIBLE_GAMING', 'vi-VN', '1.0.0', 'Chơi có trách nhiệm', '# Chơi có trách nhiệm\n\n1. Hãy giải trí có trách nhiệm và không vượt quá khả năng tài chính.\n2. Bạn có thể thiết lập hạn mức nạp, lỗ ngày, tạm nghỉ hoặc tự loại trừ bất cứ lúc nào.\n3. Giảm hạn mức có hiệu lực ngay; tăng hạn mức cần chờ 24 giờ.', 0, 1, CURRENT_TIMESTAMP
FROM (SELECT 1 AS dummy) t
WHERE NOT EXISTS (SELECT 1 FROM sys_legal_document WHERE doc_type = 'RESPONSIBLE_GAMING' AND locale = 'vi-VN');

INSERT INTO sys_legal_document (doc_type, locale, version, title, content_md, require_reconsent, published, update_time)
SELECT 'RESPONSIBLE_GAMING', 'hi-IN', '1.0.0', 'जिम्मेदार गेमिंग', '# जिम्मेदार गेमिंग\n\n1. कृपया जिम्मेदारी से खेलें और अपनी आर्थिक क्षमता से अधिक दांव न लगाएं।\n2. आप कभी भी जमा सीमा, दैनिक नुकसान सीमा, कूलिंग-ऑफ या स्व-बहिष्कार सेट कर सकते हैं।\n3. सीमा घटाना तुरंत लागू होता है; बढ़ाने के लिए 24 घंटे प्रतीक्षा आवश्यक है।', 0, 1, CURRENT_TIMESTAMP
FROM (SELECT 1 AS dummy) t
WHERE NOT EXISTS (SELECT 1 FROM sys_legal_document WHERE doc_type = 'RESPONSIBLE_GAMING' AND locale = 'hi-IN');

-- COOKIE
INSERT INTO sys_legal_document (doc_type, locale, version, title, content_md, require_reconsent, published, update_time)
SELECT 'COOKIE', 'zh-CN', '1.0.0', 'Cookie 政策', '# Cookie 政策\n\n1. 必要 Cookie 用于维持登录状态与基础安全防护。\n2. 您可选择是否允许统计分析类 Cookie。\n3. 可随时通过清除浏览器本地存储重置偏好。', 0, 1, CURRENT_TIMESTAMP
FROM (SELECT 1 AS dummy) t
WHERE NOT EXISTS (SELECT 1 FROM sys_legal_document WHERE doc_type = 'COOKIE' AND locale = 'zh-CN');

INSERT INTO sys_legal_document (doc_type, locale, version, title, content_md, require_reconsent, published, update_time)
SELECT 'COOKIE', 'en-US', '1.0.0', 'Cookie Policy', '# Cookie Policy\n\n1. Essential cookies maintain authentication and core platform security.\n2. You can choose whether to allow optional analytics cookies.\n3. You may reset your preferences anytime by clearing browser storage.', 0, 1, CURRENT_TIMESTAMP
FROM (SELECT 1 AS dummy) t
WHERE NOT EXISTS (SELECT 1 FROM sys_legal_document WHERE doc_type = 'COOKIE' AND locale = 'en-US');

INSERT INTO sys_legal_document (doc_type, locale, version, title, content_md, require_reconsent, published, update_time)
SELECT 'COOKIE', 'pt-BR', '1.0.0', 'Política de Cookies', '# Política de Cookies\n\n1. Cookies essenciais mantêm autenticação e segurança básica.\n2. Você pode escolher se aceita cookies opcionais de análise.\n3. Suas preferências podem ser redefinidas limpando o armazenamento local.', 0, 1, CURRENT_TIMESTAMP
FROM (SELECT 1 AS dummy) t
WHERE NOT EXISTS (SELECT 1 FROM sys_legal_document WHERE doc_type = 'COOKIE' AND locale = 'pt-BR');

INSERT INTO sys_legal_document (doc_type, locale, version, title, content_md, require_reconsent, published, update_time)
SELECT 'COOKIE', 'vi-VN', '1.0.0', 'Chính sách Cookie', '# Chính sách Cookie\n\n1. Cookie thiết yếu duy trì đăng nhập và bảo mật nền tảng.\n2. Bạn có thể chọn chấp nhận cookie phân tích tùy chọn hay không.\n3. Bạn có thể đặt lại lựa chọn bất kỳ lúc nào bằng cách xóa bộ nhớ trình duyệt.', 0, 1, CURRENT_TIMESTAMP
FROM (SELECT 1 AS dummy) t
WHERE NOT EXISTS (SELECT 1 FROM sys_legal_document WHERE doc_type = 'COOKIE' AND locale = 'vi-VN');

INSERT INTO sys_legal_document (doc_type, locale, version, title, content_md, require_reconsent, published, update_time)
SELECT 'COOKIE', 'hi-IN', '1.0.0', 'कुकी नीति', '# कुकी नीति\n\n1. आवश्यक कुकीज़ लॉगिन और बुनियादी सुरक्षा बनाए रखने हेतु प्रयुक्त होती हैं।\n2. आप वैकल्पिक एनालिटिक्स कुकीज़ की अनुमति चुन सकते हैं।\n3. ब्राउज़र स्टोरेज साफ कर आप कभी भी अपनी प्राथमिकताएं रीसेट कर सकते हैं।', 0, 1, CURRENT_TIMESTAMP
FROM (SELECT 1 AS dummy) t
WHERE NOT EXISTS (SELECT 1 FROM sys_legal_document WHERE doc_type = 'COOKIE' AND locale = 'hi-IN');

-- 9. sys_menu 与 sys_role_menu 幂等种子（166~169 关联 role_id = 1 超级管理员）
INSERT INTO sys_menu (id, parent_id, menu_name, path, component, icon, permission, menu_type, sort_order, visible, create_time)
SELECT 166, 29, '动态法律协议', '/ops/legal-docs', 'ops/legal-docs/index', 'Document', 'ops:legal:list', 2, 12, 1, CURRENT_TIMESTAMP
FROM (SELECT 1 AS dummy) t
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 166);

INSERT INTO sys_menu (id, parent_id, menu_name, path, component, icon, permission, menu_type, sort_order, visible, create_time)
SELECT 167, 5, 'KYC 实名审核', '/member/kyc', 'member/kyc/index', 'UserFilled', 'member:kyc:list', 2, 12, 1, CURRENT_TIMESTAMP
FROM (SELECT 1 AS dummy) t
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 167);

INSERT INTO sys_menu (id, parent_id, menu_name, path, component, icon, permission, menu_type, sort_order, visible, create_time)
SELECT 168, 166, '保存法律协议', '', '', '', 'ops:legal:save', 3, 1, 1, CURRENT_TIMESTAMP
FROM (SELECT 1 AS dummy) t
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 168);

INSERT INTO sys_menu (id, parent_id, menu_name, path, component, icon, permission, menu_type, sort_order, visible, create_time)
SELECT 169, 167, '审核KYC', '', '', '', 'member:kyc:audit', 3, 1, 1, CURRENT_TIMESTAMP
FROM (SELECT 1 AS dummy) t
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 169);

INSERT INTO sys_role_menu (role_id, menu_id)
SELECT 1, 166 FROM (SELECT 1 AS dummy) t
WHERE NOT EXISTS (SELECT 1 FROM sys_role_menu WHERE role_id = 1 AND menu_id = 166);

INSERT INTO sys_role_menu (role_id, menu_id)
SELECT 1, 167 FROM (SELECT 1 AS dummy) t
WHERE NOT EXISTS (SELECT 1 FROM sys_role_menu WHERE role_id = 1 AND menu_id = 167);

INSERT INTO sys_role_menu (role_id, menu_id)
SELECT 1, 168 FROM (SELECT 1 AS dummy) t
WHERE NOT EXISTS (SELECT 1 FROM sys_role_menu WHERE role_id = 1 AND menu_id = 168);

INSERT INTO sys_role_menu (role_id, menu_id)
SELECT 1, 169 FROM (SELECT 1 AS dummy) t
WHERE NOT EXISTS (SELECT 1 FROM sys_role_menu WHERE role_id = 1 AND menu_id = 169);
