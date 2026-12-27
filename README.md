# 智能仓储采购管理系统

Spring Boot、MyBatis-Plus、MySQL、Redis 和 Vue 2 实现的仓储采购项目。支持供应商选购、购物车、订单、库存流水、角色权限及 AI 工具查询。

## 源码目录

- backend 中的 sky-common、sky-pojo、sky-server 分别提供公共组件、数据对象与业务服务。
- frontend 包含 Vue 页面、接口封装与前端测试，开发代理默认指向本机 8080 端口。

## 本地配置

启动后端前配置 DB_USERNAME、DB_PASSWORD、ADMIN_JWT_SECRET 和 USER_JWT_SECRET。按需配置 DB_HOST、REDIS_HOST、REDIS_PASSWORD、DEEPSEEK_API_KEY 以及 OSS_ENDPOINT、OSS_BUCKET、OSS_ACCESS_KEY_ID、OSS_ACCESS_KEY_SECRET。请将真实值保存在本地环境变量中。

此备份不含数据库数据、完整建表脚本或 Redis 快照。backend/sql/cart-permission.sql 仅用于已有表的购物车权限配置。恢复时需要已初始化的 MySQL 库和 Redis 服务。
