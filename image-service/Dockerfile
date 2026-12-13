# Servicio de imágenes de Goblin Master.
# Compilación: docker build -t goblinmaster-images .
# Las imágenes se guardan en /data/images: montá ahí un volumen persistente.

FROM node:24-alpine AS build
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci
COPY tsconfig.json tsconfig.build.json ./
COPY src ./src
RUN npm run build && npm prune --omit=dev

FROM node:24-alpine
ENV NODE_ENV=production \
    HOST=0.0.0.0 \
    PORT=3100 \
    STORAGE_DIR=/data/images
WORKDIR /app
COPY --from=build --chown=root:root /app/node_modules ./node_modules
COPY --from=build --chown=root:root /app/dist ./dist
COPY --chown=root:root package.json ./
# El código es de root y de solo lectura para el usuario que corre el servicio; solo
# /data/images es escribible.
RUN mkdir -p /data/images && chown node:node /data/images && chmod 700 /data/images
USER node
VOLUME ["/data/images"]
EXPOSE 3100
HEALTHCHECK --interval=30s --timeout=5s --start-period=10s --retries=3 \
  CMD node -e "fetch('http://127.0.0.1:'+process.env.PORT+'/health').then(r=>process.exit(r.ok?0:1)).catch(()=>process.exit(1))"
CMD ["node", "dist/server.js"]
