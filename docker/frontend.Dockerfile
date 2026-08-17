# 多阶段构建：Node 构建 → Nginx 运行静态文件
FROM node:22-alpine AS build
WORKDIR /app

COPY frontend/package*.json ./
RUN npm install --registry=https://registry.npmmirror.com

COPY frontend/ ./
RUN npm run build

FROM nginx:1.27-alpine
COPY docker/nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist /usr/share/nginx/html
EXPOSE 80
