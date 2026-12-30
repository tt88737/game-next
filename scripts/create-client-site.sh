#!/usr/bin/env bash
set -euo pipefail

# 一键生成白标客户独立部署包（Linux / macOS）
# 用法: ./scripts/create-client-site.sh --site client-br --name "BrasilWin" --h5 h5.br.example.com --admin adm.br.example.com --currency BRL --symbol "R$" --theme royal-blue --lang pt-BR

SITE_CODE=""
SITE_NAME=""
H5_DOMAIN="h5.example.com"
ADMIN_DOMAIN="admin.example.com"
CURRENCY_CODE="USD"
CURRENCY_SYMBOL="$"
CURRENCY_DECIMALS="2"
CURRENCY_POSITION="PREFIX"
THEME_PRESET="black-gold"
DEFAULT_LANG="en-US"
ENABLED_LANGS="en-US,zh-CN"
TIMEZONE="UTC"
BACKEND_PORT="8820"
ADMIN_PORT="3345"
H5_PORT="5185"

while [[ $# -gt 0 ]]; do
  case "$1" in
    --site) SITE_CODE="$2"; shift 2 ;;
    --name) SITE_NAME="$2"; shift 2 ;;
    --h5) H5_DOMAIN="$2"; shift 2 ;;
    --admin) ADMIN_DOMAIN="$2"; shift 2 ;;
    --currency) CURRENCY_CODE="$2"; shift 2 ;;
    --symbol) CURRENCY_SYMBOL="$2"; shift 2 ;;
    --decimals) CURRENCY_DECIMALS="$2"; shift 2 ;;
    --position) CURRENCY_POSITION="$2"; shift 2 ;;
    --theme) THEME_PRESET="$2"; shift 2 ;;
    --lang) DEFAULT_LANG="$2"; shift 2 ;;
    --langs) ENABLED_LANGS="$2"; shift 2 ;;
    --tz) TIMEZONE="$2"; shift 2 ;;
    --backend-port) BACKEND_PORT="$2"; shift 2 ;;
    --admin-port) ADMIN_PORT="$2"; shift 2 ;;
    --h5-port) H5_PORT="$2"; shift 2 ;;
    *) echo "未知参数: $1"; exit 1 ;;
  esac
done

if [[ ! "$SITE_CODE" =~ ^[a-z0-9][a-z0-9-]{1,30}$ ]]; then
  echo "错误: --site 仅支持小写字母、数字和中划线（2~31位）"
  exit 1
fi
if [[ -z "$SITE_NAME" ]]; then
  echo "错误: 必须指定 --name"
  exit 1
fi

REPO_ROOT="$(cd "$(dirname "$0")/.." && pwd)"
OUT_DIR="${REPO_ROOT}/sites/${SITE_CODE}"
mkdir -p "$OUT_DIR"

rand_secret() { openssl rand -base64 48 | tr -dc 'A-Za-z0-9' | head -c "${1:-24}"; }

DB_NAME="gn_${SITE_CODE//-/_}"
DB_ROOT_PWD="$(rand_secret 24)"
DB_PWD="$(rand_secret 24)"
REDIS_PWD="$(rand_secret 24)"
JWT_SECRET="$(rand_secret 48)"
if [[ ! "$H5_DOMAIN" =~ ^[a-zA-Z0-9.-]+$ ]] || [[ ! "$ADMIN_DOMAIN" =~ ^[a-zA-Z0-9.-]+$ ]]; then
  echo "错误: 域名格式非法"; exit 1
fi
if [[ ! "$CURRENCY_CODE" =~ ^[A-Z0-9_]{1,10}$ ]]; then echo "错误: --currency 非法"; exit 1; fi
if [[ ! "$CURRENCY_POSITION" =~ ^(PREFIX|SUFFIX)$ ]]; then echo "错误: --position 仅支持 PREFIX/SUFFIX"; exit 1; fi
if [[ ! "$THEME_PRESET" =~ ^(black-gold|emerald-light|royal-blue|crimson-vip)$ ]]; then echo "错误: --theme 非法"; exit 1; fi
if [[ ! "$DEFAULT_LANG" =~ ^[a-zA-Z]{2,3}(-[a-zA-Z0-9]{2,8})?$ ]]; then echo "错误: --lang 非法"; exit 1; fi
if [[ ! "$ENABLED_LANGS" =~ ^[a-zA-Z0-9,-]+$ ]]; then echo "错误: --langs 非法"; exit 1; fi
if [[ ! "$TIMEZONE" =~ ^[A-Za-z0-9_/+-]+$ ]]; then echo "错误: --tz 非法"; exit 1; fi

sql_escape() {
  local s="${1//$'\r'/}"
  s="${s//$'\n'/}"
  s="${s//\\/\\\\}"
  printf '%s' "${s//\'/\'\'}"
}

SAFE_NAME="$(sql_escape "$SITE_NAME")"
SAFE_SYMBOL="$(sql_escape "$CURRENCY_SYMBOL")"

cat > "${OUT_DIR}/.env" <<EOF
SITE_CODE=${SITE_CODE}
DB_NAME=${DB_NAME}
DB_USERNAME=gn_user
DB_ROOT_PASSWORD=${DB_ROOT_PWD}
DB_PASSWORD=${DB_PWD}
REDIS_PASSWORD=${REDIS_PWD}
JWT_SECRET=${JWT_SECRET}
JWT_EXPIRATION_SECONDS=86400
CORS_ALLOWED_ORIGINS=https://${H5_DOMAIN},https://${ADMIN_DOMAIN}
BACKEND_PORT=${BACKEND_PORT}
ADMIN_PORT=${ADMIN_PORT}
H5_PORT=${H5_PORT}
TZ=${TIMEZONE}
EOF

cat > "${OUT_DIR}/init-brand.sql" <<EOF
UPDATE sys_config SET config_value = '${SAFE_NAME}' WHERE config_key = 'site_name';
UPDATE sys_config SET config_value = '${SAFE_NAME}' WHERE config_key = 'pwa_app_name';
UPDATE sys_config SET config_value = '${CURRENCY_CODE}' WHERE config_key = 'site_currency_code';
UPDATE sys_config SET config_value = '${SAFE_SYMBOL}' WHERE config_key = 'site_currency_symbol';
UPDATE sys_config SET config_value = '${CURRENCY_DECIMALS}' WHERE config_key = 'site_currency_decimals';
UPDATE sys_config SET config_value = '${CURRENCY_POSITION}' WHERE config_key = 'site_currency_position';
UPDATE sys_config SET config_value = '${THEME_PRESET}' WHERE config_key = 'site_theme_preset';
UPDATE sys_config SET config_value = '${DEFAULT_LANG}' WHERE config_key = 'site_default_lang';
UPDATE sys_config SET config_value = '${ENABLED_LANGS}' WHERE config_key = 'site_enabled_langs';
UPDATE sys_config SET config_value = '${TIMEZONE}' WHERE config_key = 'site_timezone';
UPDATE sys_config SET config_value = 'https://${H5_DOMAIN}' WHERE config_key = 'site_h5_base_url';
EOF

cat > "${OUT_DIR}/nginx-site.conf" <<EOF
server {
    listen 80;
    server_name ${H5_DOMAIN};
    client_max_body_size 10m;
    location / {
        proxy_pass http://127.0.0.1:${H5_PORT};
        proxy_set_header Host \$host;
        proxy_set_header X-Real-IP \$remote_addr;
        proxy_set_header X-Forwarded-For \$proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto \$scheme;
    }
}

server {
    listen 80;
    server_name ${ADMIN_DOMAIN};
    client_max_body_size 10m;
    location / {
        proxy_pass http://127.0.0.1:${ADMIN_PORT};
        proxy_set_header Host \$host;
        proxy_set_header X-Real-IP \$remote_addr;
        proxy_set_header X-Forwarded-For \$proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto \$scheme;
    }
}
EOF

chmod 600 "${OUT_DIR}/.env"
echo "[OK] 已生成白标客户部署包: ${OUT_DIR}"
