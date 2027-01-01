# 企业物资采购与仓储管理平台

一个前后端分离的仓储采购项目。普通用户在客户端选购物料并确认订单，仓库员在管理端审核出入库，管理员查看全局统计、维护物料和供应商。确认下单模拟付款，不产生真实扣款。

**第一次运行**：先用 [schema.sql](backend/sql/schema.sql) 建表，再用 [data.sql](backend/sql/data.sql) 生成演示数据。项目无需云服务密钥即可体验完整的下单、库存和权限流程。AI 问答单独配置。

| 目录 | 用途 |
| --- | --- |
| [backend/sky-common](backend/sky-common) | 公共配置、常量和异常 |
| [backend/sky-pojo](backend/sky-pojo) | 数据实体、请求和响应对象 |
| [backend/sky-server](backend/sky-server) | Spring Boot 2.7、MyBatis-Plus、Sa-Token、Redis 和 AI 工具 |
| [backend/sql](backend/sql) | MySQL 建表脚本和虚构演示数据 |
| [frontend](frontend) | Vue 2、Element UI、Vuex、路由和前端测试 |

## 1. 准备环境

本地验证环境为 Git、JDK 17、Maven 3.9.9、MySQL 8.0.46、Redis、Node.js 26 和 npm 11。以下命令以 Windows PowerShell 为例。将 `java`、`mvn`、`mysql`、`node` 和 `npm` 加入 PATH，先启动本机 MySQL。默认端口为 3306。

```powershell
git clone https://github.com/Wq112-c/smart-warehouse-system.git
cd smart-warehouse-system
```

下文的每个新终端都从仓库根目录开始。**只在新的本地演示库和独立 Redis 上运行。** 不要指向生产数据库，也不要将密码、导出文件或本地配置提交到仓库。

## 2. 初始化数据库

从仓库根目录打开 MySQL 客户端。使用能建库、建表、创建和删除存储过程的本机管理账号。下面用 `root` 演示初始化，应用运行时另用低权限账号。

```powershell
mysql --default-character-set=utf8mb4 -u root -p
```

在 `mysql>` 中按顺序执行。若库名已占用，请换一个新的库名，并同步修改下文授权和启动配置。建库或建表报错时请先停止，不要继续执行后续命令。

```sql
CREATE DATABASE warehousedemo CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
USE warehousedemo;
SELECT DATABASE();
SOURCE backend/sql/schema.sql
SOURCE backend/sql/data.sql
```

`SOURCE` 是 MySQL 客户端命令，独占一行。脚本不切换数据库。建表后共 17 张表，含订单幂等记录、缓存失效任务和三条初始缓存版本。演示数据已包含购物车权限。新库不需要执行任何增量脚本。

**保存首次执行 data.sql 时显示的三组登录信息。** 每次在空库初始化都会生成独立随机密码，结果列名为 `demo_password`。这些手机号仅为本地登录标识。只要任一业务表已有记录，脚本就跳过写入，不会重置账号密码。数据脚本使用一次性存储过程，成功后自动移除。若丢失演示密码，请换一个全新的空库初始化，不要删除已有业务表。

| 身份 | 演示手机号 | 登录后可体验 |
| --- | --- | --- |
| 普通用户 | `14000000002` | 供应商选购、购物车、本人订单 |
| 仓库员 | `14000000003` | 全部订单、审核入库和出库、库存流水 |
| 管理员 | `14000000001` | 首页统计、供应商和物料维护、仓库管理 |

接着在同一 MySQL 客户端创建应用账号。**这里生成的密码只用于后端连接 MySQL**，与上表的网页密码不同。若已有只访问这个新库的专用账号，可直接使用。生成随机 MySQL 密码的语法需要 MySQL 8.0.18 或更高版本。

```sql
CREATE USER 'warehouseapp'@'localhost' IDENTIFIED BY RANDOM PASSWORD;
GRANT SELECT, INSERT, UPDATE, DELETE ON warehousedemo.* TO 'warehouseapp'@'localhost';
EXIT
```

### 从旧版演示库升级

已经用新版 schema.sql 建库的用户跳过此节。若使用提交 6e8a2fa 创建的 15 表旧库，先备份并停止所有实例写入。在库的副本上按顺序验证下列脚本，确认结果后再切换前后端。已执行过某项升级的库先核对结构，避免重复执行。不要在旧库上重跑 schema.sql 或 data.sql。

| 顺序 | 增量脚本 | 用途 |
| --- | --- | --- |
| 1 | [p1-01-order-request.sql](backend/sql/p1-01-order-request.sql) | 绑定登录用户、请求号与原订单 |
| 2 | [p1-02-manual-stock.sql](backend/sql/p1-02-manual-stock.sql) | 防止同一次手工出入库重复记账 |
| 3 | [p1-03-cart-up.sql](backend/sql/p1-03-cart-up.sql) | 检查并合并历史重复购物车行，保留原表，增加唯一键与版本号 |
| 4 | [p1-10-cache-up.sql](backend/sql/p1-10-cache-up.sql) | 建立缓存失效任务并初始化三个范围 |

使用 MySQL 客户端整文件执行，出错即停止。购物车迁移需要建表、重命名、锁表和存储过程权限。保留迁移前的完整备份。回退前停止写入并核对迁移后新增的数据，购物车和缓存的 down 脚本仅在各自文件头所列前提满足时使用。

## 3. 启动 Redis 和后端

在单独终端启动本地 Redis。以下示例用 16379 端口隔离缓存。若已启动独立实例，可直接填写它的端口。

```powershell
redis-server --bind 127.0.0.1 --port 16379 --dbfilename warehouse-demo.rdb
```

若使用已经设置密码的 Redis，请在执行 Java 启动命令前设置环境变量 `REDIS_PASSWORD`。

在另一个 PowerShell 终端进入后端目录，编译整个 Maven 项目，运行测试并启动服务。提示输入密码时填入上一步的 MySQL 应用账号密码。

```powershell
cd backend
mvn clean package

$env:DB_HOST = '127.0.0.1'
$env:SKY_DATASOURCE_DATABASE = 'warehousedemo'
$env:DB_USERNAME = 'warehouseapp'
$env:DB_PASSWORD = [System.Net.NetworkCredential]::new('', (Read-Host 'MySQL password' -AsSecureString)).Password
$env:REDIS_HOST = '127.0.0.1'
$env:SKY_REDIS_PORT = '16379'
$env:ADMIN_JWT_SECRET = [guid]::NewGuid().ToString('N')
$env:USER_JWT_SECRET = [guid]::NewGuid().ToString('N')
$env:SERVER_ADDRESS = '127.0.0.1'
$env:MYBATIS_PLUS_CONFIGURATION_LOG_IMPL = 'org.apache.ibatis.logging.nologging.NoLoggingImpl'

java -jar sky-server/target/sky-server-1.0-SNAPSHOT.jar --logging.level.com.sky.mapper=WARN
```

看到 `Started SkyApplication` 后保留该终端。后端监听 `127.0.0.1:8080`。环境变量只对当前终端有效，重新开终端要重新设置。请特别检查 `SKY_DATASOURCE_DATABASE`，它应与创建的演示库名称一致。

## 4. 启动前端

新开一个终端，从仓库根目录运行以下命令。项目使用 Vue CLI 4 和 Webpack 4，因此仅在本次开发终端设置 Node 兼容选项。

```powershell
cd frontend
$env:NODE_OPTIONS = '--openssl-legacy-provider --dns-result-order=ipv4first'
npm.cmd ci --legacy-peer-deps --no-audit --no-fund
npm.cmd run dev -- --host 127.0.0.1 --port 9528
```

浏览器打开 [登录页](http://127.0.0.1:9528/#/login)。开发服务器会将 `/dev-api` 转发到 `localhost:8080`。若要同时体验不同角色，使用不同浏览器配置文件，或退出当前账号后再登录。

## 5. 体验一次完整的采购流程

初始数据有 2 家供应商、4 种物料、2 张用户订单和 3 行订单明细。普通用户能看到自己的 1 张订单，仓库员和管理员能看到 2 张。防滑手套初始库存为 8 双，低于安全库存 10 双。购物车和 AI 日志初始为空。

1. 用普通用户登录，进入「供应商选购」，在「示例劳保用品厂」点击「选购」。
2. 防滑手套和护目镜各加入购物车 1 件。在选购弹窗中点击「查看购物车」，确认结算供应商并勾选两行。合计应为 **18.50 元**。
3. 点击「创建订单」，再点「确认下单」。在「我的订单」中记下新订单号，状态应为「已付款待入库」。
4. 用仓库员登录，在「订单管理」按新订单号找到这笔 18.50 元的订单，先点「审核入库」，再点「审核出库」。入库后两种物料分别为 9、11 件，出库后回到 8、10 件。两次操作合计新增 4 条库存流水。
5. 用管理员检查首页。若仅执行上述流程，应有 3 张订单、2 张已完成订单。预置的 `DEMO-0001` 仍待入库。

用户下单使用 `user_orders` 和 `user_order_detail`。独立采购统计使用 `purchase` 和 `purchase_detail`，初始为 1 张采购单、6 件物料、41.00 元。两类金额分开核算。

订单列表只读取摘要，点击详情后再查询明细。若建单时网络中断，可在原登录会话中重试原请求，避免重复建单。结算时服务端按数据库当前有效单价计算，订单明细保留成交价。

## 6. 测试与排查

默认 Maven 测试会跳过需要专用 MySQL 或 Redis 实例的集成测试。这些测试会重建或写入测试表，只能使用隔离测试环境。

| 检查项 | 在对应目录执行 |
| --- | --- |
| 后端单元测试 | `backend` 下执行 `mvn test` |
| 前端单元测试 | `frontend` 下执行 `npm.cmd run test:unit -- --runInBand` |
| 前端生产构建 | `frontend` 下执行 `npm.cmd run build:prod`，沿用第 4 步的 Node 选项 |

- **数据库连不上**：检查 MySQL 是否运行、账号是否仅获演示库授权，以及启动后端的终端是否设置了正确的库名、主机和密码。非默认端口可设置 `SKY_DATASOURCE_PORT`。
- **缓存或登录异常**：检查 Redis 实例及端口，设置了认证的实例还需要 `REDIS_PASSWORD`。不同演示库请使用独立的 Redis，避免复用旧缓存。
- **安装依赖遇到证书错误**：先核对系统信任链。支持该选项的 Node.js 可以在第 4 步的 `NODE_OPTIONS` 末尾追加 ` --use-system-ca`，不要关闭证书验证。
- **可选服务**：AI 问答需要在后端环境设置自己的 `DEEPSEEK_API_KEY` 并重启。提问及相关工具结果可能会发送给模型服务，请仅使用演示数据。对象存储按需配置 `OSS_ENDPOINT`、`OSS_BUCKET`、`OSS_ACCESS_KEY_ID` 和 `OSS_ACCESS_KEY_SECRET`。
- **使用范围**：当前登录逻辑兼容旧版 MD5 存储格式，演示环境只绑定本机。请勿直接暴露到公网。部署前应升级密码存储方式、检查依赖和日志配置，并将密钥交给部署环境管理。
