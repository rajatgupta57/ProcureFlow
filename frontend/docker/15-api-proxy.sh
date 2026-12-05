#!/bin/sh
set -eu

CONF_FILE="/etc/nginx/conf.d/api-proxy.inc"

if [ -n "${BACKEND_UPSTREAM:-}" ]; then
  cat > "${CONF_FILE}" <<EOF
location /api/ {
    proxy_pass ${BACKEND_UPSTREAM};
    proxy_http_version 1.1;
    proxy_set_header Host \$host;
    proxy_set_header X-Real-IP \$remote_addr;
    proxy_set_header X-Forwarded-For \$proxy_add_x_forwarded_for;
    proxy_set_header X-Forwarded-Proto \$scheme;
    client_max_body_size 11M;
}
EOF
else
  : > "${CONF_FILE}"
fi
