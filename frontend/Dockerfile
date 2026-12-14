# Ảnh build giao diện: Node 24 (node:24-alpine), cùng bản Node với CI (ci-dev.yml, node-version 24).
# Phát bản build bằng gói `serve` (cổng 3000, -s: đường dẫn lạ trả index.html để router của SPA xử lý).
FROM node:24-alpine AS base

WORKDIR /app/refine

FROM base AS deps

COPY package.json yarn.lock* package-lock.json* pnpm-lock.yaml* .npmrc* ./

RUN \
  if [ -f yarn.lock ]; then yarn --frozen-lockfile; \
  elif [ -f package-lock.json ]; then npm ci; \
  elif [ -f pnpm-lock.yaml ]; then yarn global add pnpm && pnpm i --frozen-lockfile; \
  else echo "Lockfile not found." && exit 1; \
  fi

FROM base AS builder

ENV NODE_ENV=production

# Địa chỉ API nướng vào bản build. Sau nginx cùng tên miền thì để /api.
ARG VITE_API_URL=/api
ENV VITE_API_URL=${VITE_API_URL}

COPY --from=deps /app/refine/node_modules ./node_modules

COPY . .

RUN npm run build

FROM base AS runner

ENV NODE_ENV=production

RUN npm install -g serve

COPY --from=builder /app/refine/dist ./

USER node

CMD ["serve", "-s"]
