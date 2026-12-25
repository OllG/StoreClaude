FROM node:24@sha256:94e2ee3f505eff24c7ce2b866a6df9285f9652c42c9beefd1070ec3effc13e1f AS build
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci
COPY . .
RUN npx ng build --configuration production

# Runs as a non-root user, so it listens on 8080
FROM nginxinc/nginx-unprivileged:stable-alpine@sha256:f5116ed4606f3eb015dd4a8e28cb9b351476dc0ad4bc6e9f93b19cec130cdf03
# Security fixes published after the base image was built
USER root
RUN apk upgrade --no-cache
USER nginx
# Requests per visitor IP (nginx syntax); docker-compose.e2e.yml raises them for the test suite
ENV RATE_LOGIN=10r/m RATE_REGISTER=5r/m RATE_ORDER=6r/m RATE_TRACK=30r/m
# The only address whose CF-Connecting-IP header is believed (the tunnel service)
ENV TRUSTED_PROXY=172.30.57.10
# Substitute only these in the template, never nginx's own $variables
ENV NGINX_ENVSUBST_FILTER="^(RATE_[A-Z]+|TRUSTED_PROXY)$"
COPY nginx/default.conf.template /etc/nginx/templates/default.conf.template
COPY nginx/api_proxy.conf /etc/nginx/api_proxy.conf
COPY --from=build /app/dist/frontend/browser /usr/share/nginx/html
EXPOSE 8080
