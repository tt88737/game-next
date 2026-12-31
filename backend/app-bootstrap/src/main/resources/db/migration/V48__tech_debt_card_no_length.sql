-- T5: 对齐 member_bank_card.card_no 与 wallet_account 长度至 128 字符，兼容长 PIX Email 等收款账号
ALTER TABLE member_bank_card MODIFY COLUMN card_no VARCHAR(128) NOT NULL COMMENT '银行卡号/收款账号';
