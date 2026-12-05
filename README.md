# 画师参考图助手 (Artist Reference Helper)

面向画师的 AI 参考图管理工具，基于 Chinese-CLIP 向量检索，支持**文搜图**、**图搜图**、**网络搜图**、**灵感板管理**、**参考台**、**相似图审查**和**批量导入**。

## 功能概览

| 功能 | 说明 |
|------|------|
| 文搜图 | 输入中/英文文字描述，从本地图库中检索语义相似的参考图 |
| 图搜图 | 上传、拖入或 Ctrl+V 粘贴一张图片，检索风格/内容相似的参考图 |
| 网络搜图 | 从 Pixabay / Pexels 搜索远程图片，一键保存到本地并自动建立索引 |
| 图库浏览 | 分页浏览本地图库全部图片（每页 20 张），按入库顺序倒序，最新图片在前 |
| 批量选择 | 图库、文搜图、图搜图页均提供「批量选择」模式，勾选多张后可一次性加入同一个灵感板或当前参考台；灵感板内同样支持批量选择与逐张预览，可跨页累计选择（全选本页 / 全选本板），也可把所选图片批量移出当前板（不影响图库和其他板） |
| 灵感板 | 创建画板、收集图片，用于归纳和整理参考图；板内图片可直接拖到左侧任意灵感板完成二次归类（两边都保留该图），板内图片按加入时间倒序（最新收藏在最前）并分页展示（每页 20 张），名称和描述可随时修改，移除图片前会二次确认 |
| 参考台 | 独立于灵感板的参考图暂存区，按「组」保存历史记录：从图库、检索结果或灵感板一键加入当前组，点开任一组即可恢复图片与布局；全屏画布支持自由拖动、四边/四角缩放、点击置顶、自动平铺和框内滚轮缩放（放大后拖动图片平移），布局自动保存到服务端，关闭浏览器后仍能恢复 |
| 相似图审查 | 「相似图」页可按 0.90–1.00 的阈值扫描候选重复图片，按组展示相似度并标记「建议保留」项，人工确认后批量删除；删除时会同步清理灵感板/参考台关联并压缩 FAISS 行号 |
| 批量导入 | 浏览器多选、拖拽或 Ctrl+V 粘贴上传，或把图片放进局域网共享目录（含子文件夹，自动递归）后一键导入；两者都有实时进度，内容重复的图片自动跳过 |

## 技术架构

```
浏览器 (Vue 3 SPA)
      │  只访问 8080：/api/** 与 /py/**
      ▼
Spring Boot (:8080)  ──/py/**──►  Python FastAPI (:8000)
  ├ 静态页面 (Vue 构建产物)          ├ Chinese-CLIP ViT-L
  ├ JPA / Hibernate                  ├ FAISS 向量检索
  └ /py 反向代理（流式转发）          └ 图片服务 / 网络搜图
      │                                  │
      ▼                                  ▼
   PostgreSQL (5432)  ◄───────────  psycopg (raw SQL)
```

浏览器只需要访问 Spring Boot（8080）。前端里的 `/py/**` 请求由 Spring Boot 反向代理到 Python（去掉 `/py` 前缀），图片、网络搜图同理，因此生产环境不需要给 Python 开公网端口，也不依赖 CORS。

- **Java 后端**：Spring Boot 提供 REST API、静态页面托管、灵感板与参考台 CRUD，以及 `/py/**` 流式反向代理
- **Python 微服务**：FastAPI 加载 Chinese-CLIP 模型 + FAISS 索引，提供向量检索、图片代理、网络搜图、批量上传与共享目录导入
- **数据库**：PostgreSQL 存储图片元数据、灵感板关系与参考台分组/布局，Java 通过 JPA、Python 通过 psycopg 共同访问
- **前端**：Vue 3 + Vite + TypeScript + Naive UI + Pinia，构建产物由 Spring Boot 静态托管

## 环境要求

| 依赖 | 版本 |
|------|------|
| JDK | 17+ |
| Python | 3.11+ |
| PostgreSQL | 12+ |
| Maven | 3.8+ |
| Node.js | 20+ |

## 快速开始

### 1. 配置环境变量

```bash
# 必需
set DB_PASSWORD=your_postgres_password

# 可选 - 网络搜图
set PIXABAY_API_KEY=your_pixabay_key
set PEXELS_API_KEY=your_pexels_key

# 可选 - 百度翻译（提升中文查询 Pixabay 搜索效果）
set BAIDU_APPID=your_baidu_appid
set BAIDU_APPKEY=your_baidu_appkey

# 可选 - 局域网共享目录批量导入（「导入图片」页的共享目录按钮读取此目录）
set IMPORT_DIR=\\NAS\refs
```

### 2. 启动 PostgreSQL

确保 PostgreSQL 在 `localhost:5432` 运行，数据库名为 `postgres`。表结构由 Hibernate 自动创建（`ddl-auto: update`）。

### 3. 启动 Python 微服务

```bash
cd python-service

# 创建虚拟环境（首次）
python -m venv .venv
.venv\Scripts\activate

# 安装依赖
pip install -r requirements.txt

# 启动服务（端口 8000）
python search_service.py
```

> **Windows 用户注意**：cn_clip 安装可能需要先安装二进制 wheel，再 `pip install cn_clip --no-deps`。详见 [lmdb 构建问题](https://github.com/OFA-Sys/Chinese-CLIP/issues)。

### 4. 构建前端（必需）

`src/main/resources/static/` 是构建产物，已加入 `.gitignore`、**不入库**，因此克隆项目后必须先构建，否则 Spring Boot 无页面可托管。

```bash
cd frontend

# 安装依赖（首次）
npm install

# 生产构建（输出到 src/main/resources/static）
npm run build
```

开发时可选择两种方式之一：

```bash
# 方式 A：构建后由 Spring Boot 托管，改完代码需重新 npm run build
npm run build && mvn spring-boot:run

# 方式 B：Vite 热更新，浏览器访问 http://localhost:5173
npm run dev
```

> **方式 B** 下 Vite 开发服务器把 `/api`、`/py` 都代理到 Spring Boot (8080)，再由 Spring Boot 把 `/py/**` 转发给 Python (8000)，与生产方式完全一致，因此启动 Vite 时两个后端服务都要跑。
> **方式 A** 下浏览器只访问 8080，`/py/**` 由 Spring Boot 转发到 `clip.service.base-url`（默认 `http://127.0.0.1:8000`），与开发环境行为一致。

### 5. 启动 Spring Boot

```bash
# 项目根目录
mvn spring-boot:run
```

### 6. 访问应用

- 生产构建方式：浏览器打开 **http://localhost:8080**
- Vite 开发方式：浏览器打开 **http://localhost:5173**

首次使用时 FAISS 索引为空：在「导入图片」页上传图片，索引会自动建立；如果数据库里已有图片记录，点侧边栏底部的「重建索引」。

## 项目结构

```
artist-ref-helper/
├── pom.xml                              # Maven 构建配置
├── src/main/java/com/example/artist/
│   ├── ArtistRefApplication.java        # Spring Boot 入口
│   ├── config/
│   │   ├── ClipConfig.java              # WebClient 配置
│   │   ├── PythonProxyConfig.java       # /py 代理注册
│   │   └── PythonProxyFilter.java       # 流式转发到 Python 服务
│   ├── controller/
│   │   ├── ImageController.java         # 图片搜索 API
│   │   ├── BoardController.java         # 灵感板 API
│   │   └── ReferenceSessionController.java # 参考台 API
│   ├── model/                           # JPA 实体
│   ├── repository/                      # Spring Data JPA
│   ├── service/
│   │   ├── ImageService.java            # 图片搜索业务逻辑
│   │   ├── InspirationBoardService.java # 灵感板业务逻辑
│   │   └── ReferenceSessionService.java # 参考台分组与布局逻辑
│   └── dto/                             # 响应 DTO
├── src/main/resources/
│   ├── application.yml                  # 应用配置
│   ├── logback-spring.xml               # 日志配置
│   └── static/                          # 前端构建产物（不入库，由 npm run build 生成）
├── frontend/                            # Vue 3 前端项目
│   ├── package.json
│   ├── vite.config.ts                   # Vite 配置（代理、构建输出）
│   ├── src/
│   │   ├── main.ts
│   │   ├── App.vue
│   │   ├── router/                      # Vue Router 路由
│   │   ├── stores/                      # Pinia 状态管理
│   │   ├── api/                         # Axios API 封装
│   │   ├── types/                       # TypeScript 类型定义
│   │   ├── views/                       # 页面视图
│   │   ├── components/                  # 组件（图库卡片、灵感板、参考台画布等）
│   │   └── utils/                       # 工具函数
│   └── ...
├── python-service/
│   ├── search_service.py                # FastAPI 主服务
│   ├── clip_embedding.py                # CLIP 模型加载与编码
│   ├── db.py                            # PostgreSQL 直连（psycopg）
│   ├── requirements.txt                 # Python 依赖
│   ├── models/                          # Chinese-CLIP 模型权重
│   ├── storage/                         # 本地图片存储（统一目录）
│   └── index/                           # FAISS 索引文件
└── docs/                                # 设计文档
```

## API 接口

### 图片搜索（Spring Boot :8080）

| 方法 | 路径 | 说明 |
|------|------|------|
| GET | `/api/images/search/text` | 文搜图（参数：`query`, `topK`, `threshold`） |
| POST | `/api/images/search/similar` | 图搜图（multipart 上传图片，`topK`, `threshold`） |
| GET | `/api/images/browse` | 图库浏览（参数：`page`，每页 20 张，按 FAISS 行号倒序） |
| POST | `/api/images/index` | 触发异步重建 FAISS 索引（立即返回 202） |
| GET | `/api/images/index/status` | 索引重建进度（`running` / `processed` / `total` / `encoded` / `skipped` / `errors`） |
| GET | `/api/images/duplicates` | 相似图扫描（参数：`threshold`，默认 0.98）；返回候选分组，仅供人工审查，不自动删除 |
| ALL | `/py/**` | 反向代理到 Python 服务（去掉 `/py` 前缀，流式转发；仅放行下方白名单） |

`/py` 白名单：`/images/view`、`/images/delete`、`/pixabay/search`、`/pexels/search`、`/remote/save`、`/upload`、`/upload/status`、`/import`、`/import/status`，其余路径返回 404。

### 灵感板（Spring Boot :8080）

| 方法 | 路径 | 说明 |
|------|------|------|
| POST | `/api/boards` | 创建灵感板，返回摘要 |
| GET | `/api/boards` | 获取所有灵感板摘要（含 `imageCount`，不含图片明细） |
| GET | `/api/boards/{boardId}` | 获取灵感板详情（含图片，按加入时间倒序） |
| PUT | `/api/boards/{boardId}` | 更新灵感板（名称、描述），返回摘要 |
| DELETE | `/api/boards/{boardId}` | 删除灵感板 |
| POST | `/api/boards/{boardId}/images/{imageId}` | 添加单张图片到灵感板，返回摘要 |
| POST | `/api/boards/{boardId}/images/batch` | 批量添加图片到灵感板，返回摘要与计数 |
| DELETE | `/api/boards/{boardId}/images/{imageId}` | 从灵感板移除图片，返回摘要 |
| POST | `/api/boards/{boardId}/images/remove-batch` | 批量移出图片，返回摘要与移除数量 |

批量添加请求体为 `{"imageIds": [1, 2, 3]}`，返回 `{"board": {..., "imageCount": 10}, "added": 2, "skipped": 1}`；已在灵感板中的图片会计入 `skipped`，单次上限由 `board.batch.max-images` 控制（默认 2000）。批量移出使用同样的请求体，返回 `{"board": {..., "imageCount": 8}, "removed": 2}`，只解除图片与当前板的关联，不影响图库和其他灵感板。

### 参考台（Spring Boot :8080）

| 方法 | 路径 | 说明 |
|------|------|------|
| POST | `/api/reference-sessions` | 新建参考台，返回摘要 |
| GET | `/api/reference-sessions` | 获取所有参考台摘要（含 `imageCount`，按最近使用排序） |
| GET | `/api/reference-sessions/{sessionId}` | 获取参考台详情（含图片与布局） |
| PUT | `/api/reference-sessions/{sessionId}` | 重命名参考台，返回摘要 |
| DELETE | `/api/reference-sessions/{sessionId}` | 删除参考台及其布局（不删除图片） |
| POST | `/api/reference-sessions/{sessionId}/images/batch` | 批量加入图片，返回摘要与计数 |
| POST | `/api/reference-sessions/{sessionId}/images/remove-batch` | 批量移出图片，返回摘要与移除数量 |
| PUT | `/api/reference-sessions/{sessionId}/layout` | 保存画布布局，返回摘要 |

参考台与灵感板相互独立：一组参考台 = 一组暂存图片 + 一份画布布局。创建时可传 `{"name": "..."}`，留空则使用「未命名参考台」（最长 60 字符）。批量加入请求体为 `{"imageIds": [1, 2, 3]}`，返回 `{"session": {...}, "added": 2, "skipped": 1}`，单组上限由 `reference.session.max-images` 控制（默认 100）。布局请求体为 `{"items": [{"imageId": 1, "x": 120, "y": 80, "width": 420, "height": 300, "zIndex": 3, "scale": 1.8, "offsetX": 40, "offsetY": -20}]}`，坐标单位为像素，`scale` 为框内图片缩放比例（0.25–8），`offsetX/offsetY` 为放大后的平移量；服务端会把坐标钳制为非负、宽高限制为至少 40，并限制缩放与平移范围。删除参考台只删除分组和布局，图片和灵感板不受影响。

### 批量导入（浏览器经 `/py/**` 访问）

| 方法 | 路径 | 说明 |
|------|------|------|
| POST | `/py/upload` | 上传多张本地图片（multipart，后台处理） |
| GET | `/py/upload/status` | 上传进度（前端 500ms 轮询） |
| POST | `/py/import` | 从 `IMPORT_DIR` 批量导入（递归所有子文件夹） |
| GET | `/py/import/status` | 共享目录导入进度 |

两个接口都是异步任务：POST 立即返回，实际转换在后台线程执行，同一时刻只允许一个任务（重复提交返回 409）。文件已存在于 `storage/` 的图片会被跳过并在 `skipped` 中计数。

共享目录导入会递归扫描 `IMPORT_DIR` 下的所有子文件夹，并以**相对路径**作为入库文件名（如 `风景/01.jpg`），因此不同子目录中的同名文件不会互相覆盖，`storage/` 也会保持与源目录一致的层级结构。

### Python 微服务（:8000，浏览器经 `/py/**` 访问）

| 方法 | 路径 | 说明 |
|------|------|------|
| GET | `/health` | 健康检查（返回索引向量数） |
| POST | `/search/text` | CLIP 文字检索 |
| POST | `/search/image` | CLIP 图片检索 |
| GET | `/images/view` | 图片文件代理 |
| POST | `/images/delete` | 删除图片（请求体 `{"ids": [1, 2]}`，同时删除数据库记录与灵感板/参考台关联、删文件并压缩 FAISS 行号） |
| GET | `/pixabay/search` | Pixabay 网络搜图 |
| GET | `/pexels/search` | Pexels 网络搜图 |
| POST | `/remote/save` | 保存远程图片并编码入库（仅允许 Pixabay / Pexels 域名） |
| POST | `/upload` | 批量上传本地图片（`/upload/status` 查进度） |
| POST | `/import` | 从 `IMPORT_DIR` 批量导入（`/import/status` 查进度） |

## 配置说明

所有配置集中在 `src/main/resources/application.yml`，敏感信息通过环境变量注入：

| 配置项 | 环境变量 | 默认值 | 说明 |
|--------|----------|--------|------|
| 数据库密码 | `DB_PASSWORD` | - | PostgreSQL 密码（必需） |
| 数据库用户 | `DB_USER` | `postgres` | PostgreSQL 用户名 |
| 图片存储目录 | `STORAGE_DIR` | `python-service/storage` | 图片实际存放目录；数据库只保存相对该目录的路径 |
| 索引目录 | `INDEX_DIR` | `python-service/index` | FAISS 索引与 id 映射目录（`INDEX_PATH`/`IDS_PATH` 由它派生） |
| 模型目录 | `MODEL_DIR` | `python-service/models` | Chinese-CLIP 模型缓存目录 |
| Pixabay Key | `PIXABAY_API_KEY` | - | Pixabay API 密钥 |
| Pexels Key | `PEXELS_API_KEY` | - | Pexels API 密钥 |
| 百度翻译 ID | `BAIDU_APPID` | - | 中译英 App ID |
| 百度翻译密钥 | `BAIDU_APPKEY` | - | 中译英密钥 |
| 共享导入目录 | `IMPORT_DIR` | - | 共享目录批量导入的来源目录（可选） |
| Python 服务地址 | `CLIP_SERVICE_BASE_URL` | `http://127.0.0.1:8000` | 覆盖 `clip.service.base-url`（容器内指向 `http://python:8000`） |

关键应用参数：

| 参数 | 默认值 | 说明 |
|------|--------|------|
| `clip.service.base-url` | `http://127.0.0.1:8000` | Python 服务地址（Java 直连与 `/py` 代理共用） |
| `clip.service.proxy-timeout-seconds` | `300` | `/py/**` 代理等待 Python 响应头的超时（批量上传时 CLIP 编码较慢，故放宽） |
| `image.search.top-k` | `20` | 默认返回结果数 |
| `image.search.threshold` | `0.2` | 相似度阈值 |
| `image.search.timeout-seconds` | `30` | 搜索与索引状态查询超时（重建本身已异步） |
| `image.duplicates.threshold` | `0.98` | 相似图扫描默认阈值（允许 0.90–1.0，1.0 表示完全相同） |
| `image.duplicates.timeout-seconds` | `300` | 相似图同步扫描超时，图库较大时需放宽 |
| `board.batch.max-images` | `2000` | 单次批量加入灵感板的图片数量上限 |
| `reference.session.max-images` | `100` | 单个参考台可暂存的图片数量上限 |

## 打包与部署

前端构建产物会被打进 jar（`BOOT-INF/classes/static/`），所以**打包顺序是先前端、后 Maven**：

```bash
# 1. 构建前端（产物落到 src/main/resources/static，该目录不入库）
cd frontend && npm run build && cd ..

# 2. 打包可执行 fat jar（约 59MB，含全部依赖）
mvn clean package -DskipTests

# 3. 运行
set DB_PASSWORD=your_postgres_password
java -jar target/artist-ref-helper-0.1.0-SNAPSHOT.jar
```

浏览器访问 **http://localhost:8080**。

### 两服务部署

生产环境只需两个进程（外加 PostgreSQL）：

| 服务 | 端口 | 对外暴露 | 说明 |
|------|------|----------|------|
| Spring Boot（含前端） | 8080 | 是 | 页面、`/api/**`、`/py/**` 代理 |
| Python FastAPI | 8000 | **否** | 默认绑定 `127.0.0.1`，仅本机可访问；跨机部署时改为 `0.0.0.0` 并用防火墙限制来源 |

1. Python 服务先启动并完成索引（见「快速开始 → 3、4」）。若它与 Spring Boot 不在同一台机器，把 `clip.service.base-url` 改成实际地址。
2. 前端构建时把 `frontend/.env.production` 里的 `VITE_PYTHON_BASE` 保持为 `/py`（默认值），所有 Python 请求都会经 Spring Boot 转发。
3. 只对外开放 8080。Python 端口不必暴露，也就不需要配置 CORS 或额外的域名。

> **只改前端时**：仍需 `npm run build` 后重新打包 jar，因为产物固化在 jar 里。
> **`spring-boot-maven-plugin`** 声明在 [pom.xml](pom.xml) 的 `<build>` 段，负责 `repackage` 出可执行 jar；缺了它 `mvn package` 只会产出 200KB 的普通 jar，`java -jar` 报「没有主清单属性」。

## 核心模型

- **Chinese-CLIP ViT-L/14**：中英双语 CLIP 模型，支持跨语言图文语义匹配
- **FAISS IndexFlatIP**：基于内积（余弦相似度）的平铺向量索引，由 Python 服务管理
- **增量索引**：网络导入的新图片自动编码并追加到 FAISS，无需全量重建
- **内容去重**：入库前算 SHA-256，`reference_image.content_hash` 上的部分唯一索引（`WHERE content_hash IS NOT NULL`，由 Spring Boot 启动时创建）兜住并发入库；撞索引即按「已存在」跳过，并清掉本次写入的文件。同图不同尺寸/压缩仍按设计视为不同条目
- **参考台布局**：`reference_session_image` 为每张参考图保存绝对像素坐标（`x/y`）、宽高、层级，以及框内图片的缩放比例和平移量；首次打开画布会为未布置的图片自动寻找空位，之后按视口收敛并自动回写
