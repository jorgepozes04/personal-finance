FROM node:26-alpine AS build
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci
COPY . .
RUN npm run build

# nginx.conf resolves the upstream with "server ... resolve", which needs nginx 1.27.3 or later.
FROM nginx:1.31-alpine
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY security-headers.conf /etc/nginx/snippets/security-headers.conf
# The image writes templates to conf.d at start. By default only loopback is trusted, and nothing
# proxies from there, so the client address is the connection's own.
COPY realip.conf.template /etc/nginx/templates/realip.conf.template
ENV REAL_IP_FROM=127.0.0.1/32
COPY --from=build /app/dist /usr/share/nginx/html
