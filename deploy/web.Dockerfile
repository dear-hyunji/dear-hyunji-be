FROM node:22-alpine AS build
ARG GUEST_ORIGIN
ARG PLANNER_ORIGIN
ARG KAKAO_MAP_KEY
WORKDIR /fe
COPY --from=fe guest/package.json guest/package-lock.json guest/
COPY --from=fe planner/package.json planner/package-lock.json planner/
RUN cd guest && npm ci && cd ../planner && npm ci
COPY --from=fe . .
ENV VITE_USE_MOCK=false \
    VITE_AUTH_MODE=oauth \
    VITE_API_BASE=
RUN cd guest && VITE_OAUTH_BASE=$GUEST_ORIGIN VITE_GUEST_URL=$GUEST_ORIGIN VITE_PLANNER_URL=$PLANNER_ORIGIN \
    VITE_KAKAO_MAP_KEY=$KAKAO_MAP_KEY npm run build
RUN cd planner && VITE_OAUTH_BASE=$PLANNER_ORIGIN VITE_GUEST_URL=$GUEST_ORIGIN VITE_PLANNER_URL=$PLANNER_ORIGIN \
    VITE_KAKAO_MAP_KEY=$KAKAO_MAP_KEY npm run build

FROM caddy:2-alpine
COPY Caddyfile /etc/caddy/Caddyfile
COPY --from=build /fe/guest/dist /srv/guest
COPY --from=build /fe/planner/dist /srv/planner
