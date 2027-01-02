# AGENTS.md

面向在本仓库中工作的自动化助手与贡献者。说明项目构成、构建验证方式与文档约定；产品功能说明以 [README.md](README.md) 为准。

## 项目概览

- **影梭（GoGoGo）**：Android 位置模拟应用，支持地图选点、位置搜索、坐标输入、历史记录、轨迹模拟与悬浮摇杆。
- 包名 / applicationId：`com.yingsuo.gogogo`；应用显示名：`影梭`（`app/src/main/res/values/strings.xml`）。
- 单模块 Android 工程：`:app`（`settings.gradle`）。
- 语言与工具链：Java 11、Gradle Wrapper、AGP 8.12.1。
- SDK：`compileSdk = 34`、`targetSdk = 34`、`minSdk = 27`；仅打包 `arm64-v8a`。
- 主要依赖：Baidu LBS（`app/libs/BaiduLBS_Android.jar`）、OkHttp、xLog、Markwon、AndroidX / Material。
- 许可证：GPL-3.0-only。

## 目录结构

```
app/                         应用模块
  src/main/java/com/yingsuo/
    gogogo/                  界面与入口（WelcomeActivity、MainActivity、RouteActivity 等）
    service/ServiceGo.java   位置模拟前台服务
    route/                   轨迹数据模型与纯 Java 轨迹引擎（RouteEngine 等）
    joystick/                悬浮摇杆视图
    database/                位置、搜索历史与轨迹仓储（Room 单库 gogogo.db + 旧三库迁移）
    utils/                   地图、通用、系统兼容与分享工具
  src/main/res/              布局、字符串、图标等资源
  src/test/、src/androidTest/ 测试
  libs/                      百度地图等本地 jar
docs/                        文档索引与图片资源
  README.md                  文档目录说明
  images/                    README 与文档使用的图片
keystore/                    签名文件（上游签名配置，勿改动）
.github/                     Issue / PR 模板与 CI 工作流
```

## 构建与验证

Windows 使用 `gradlew.bat`，其他平台使用 `./gradlew`。

```bash
./gradlew assembleDebug      # 构建 Debug APK
./gradlew assembleRelease    # 构建 Release APK（开启 minify / shrinkResources）
./gradlew test               # 单元测试（JUnit）
./gradlew build              # CI 使用的完整构建检查
```

- APK 输出：`app/build/outputs/apk/<variant>/Go_<versionName>_arm64-v8a_<variant>.apk`。
- CI（`.github/workflows/build-check.yml`）监听 `main` 的 push / PR，在 JDK 17 上执行 `./gradlew build`。
- 发布工作流（`build-release.yml`）由 tag 或手动触发：`verify` job 先跑 `testDebugUnitTest` 与 `lintDebug`，通过后 `Build` job 才执行 `assembleRelease` 并签名（`build-check.yml` 另对 `main` 的 push / PR 执行完整 `build`）。
- **签名与本地配置红线**：`app/build.gradle` 的 signingConfigs（`keystore/GoGoGo.jks` 及口令）、`keystore/` 目录、`local.properties` 均保持上游/本地原样，不要修改、移出仓库或提交改动；`RELEASE_CERT_SHA256` 仅作签名后可选指纹告警，不改变签名产物。
- 修改代码后至少运行与改动相关的构建或测试，不要提交 `build/`、`.gradle/` 下的产物。

## 配置与签名

- `local.properties`（不纳入版本控制）需提供百度地图密钥：

  ```properties
  MAPS_API_KEY=...
  MAPS_SAFE_CODE=...
  ```

  由 `secrets-gradle-plugin` 读取；CI 通过仓库 Secrets 注入。
- 修改包名后，必须同步更新 `MAPS_SAFE_CODE` 中的包名，并在百度地图控制台更新 AK 的包名绑定；否则地图与定位不可用。
- `app/build.gradle` 中的 debug / release 签名配置引用 `keystore/GoGoGo.jks`，属于上游签名与本地构建约定：不要改动签名配置、移除 keystore 或改口令；也不要在文档或提交信息中扩散这些值。
- CI 在 `build-release.yml` 中使用 Secrets（`SIGNING_KEY`/`ALIAS`/`KEY_STORE_PASSWORD`/`KEY_PASSWORD`）签名；仓库变量 `RELEASE_CERT_SHA256` 配置后会在签名后强制校验证书指纹（未配置时仅告警）。

## 代码约定

- 保持 Java 与现有包结构；新增依赖前先确认是否必要。
- 用户可见文案放入 `app/src/main/res/values/strings.xml`，与现有中文风格一致；代码注释以中文为主。
- 不要重排或格式化无关代码；改动应聚焦于目标问题。
- 版本发布时同时更新 `app/build.gradle` 的 `versionCode` 与 `versionName`（版本号遵循语义化版本）。
- 新增权限、活动、服务时同步检查 `app/src/main/AndroidManifest.xml`。

## 文档约定

- `README.md` 是中文主文档，面向用户描述功能、安装与使用；不要在其中加入实现细节或开发日志。
- `README.en.md` 是英文入口，内容从简并链接回中文主文档。
- `docs/README.md` 是文档索引；新增文档放在 `docs/` 下并在此登记。
- 文档图片统一放在 `docs/images/`，引用使用相对路径（如 `docs/images/xxx.png`）。
- 整理或修改文档时保留原意，不虚构功能、版本或支持范围；事实性内容以仓库中的配置与代码为准，禁止保留未在当前源码中实现的功能描述。
- 新增/删改功能、调整 SDK 版本或修改权限与服务声明时，须同步更新 `README.md`、`docs/README.md` 与 `AGENTS.md`。
- `SECURITY.md` 描述漏洞报告流程与支持版本；`CODE_OF_CONDUCT.md` 为社区行为准则。

## 提交与协作

- 提交信息采用 `type(scope): 描述` 形式，描述可用中文；仓库使用的类型包括 `feat`、`fix`、`docs`、`chore`、`style`、`perf`、`refactor`、`test`、`build`、`ci`。
- 发布工作流依据提交类型生成 Changelog，提交类型需准确。
- 提交 PR 时按 `.github/PULL_REQUEST_TEMPLATE.md` 填写，并说明是否需要更新文档与变更记录。
- 不要提交 `local.properties`、`build/`、`.gradle/`、IDE 配置等本地产物。

## 产品与风险决策（已确认，2027-01-01）

- D1 更新源：`xieansecn/GoGoGo`（已落地到 MainActivity 常量）。
- D2 签名：上游签名配置与本地配置保持不动，禁止移除 keystore、改口令或轮换签名。
- D3 进度语义：双字段方案——`legProgress`/`progress` 表示当前单程完成比例，`positionFractionFromOrigin` 表示距起点占全程比例（去程相等，返程为 1-legProgress；已实现并有 PING_PONG 单测）。
- D4 进程被杀恢复：不自动恢复，`ServiceGo.onStartCommand` 返回 `START_NOT_STICKY`（已实现）。
- D5 悬浮窗：不绑定核心模拟，无悬浮窗权限也可后台运行（MainActivity/RouteActivity 不再阻断，ServiceGo.initJoyStick 无权限时跳过创建）；权限被撤销时安全清理 View，通知栏提供停止入口（清理部分已实现）。
- D6 Provider 降级：GPS/Network 任一成功可继续并显式标记降级，全部失败告警（已实现：`ProviderHealth` 聚合健康状态并写入快照与通知栏，`MockLocationGateway` 唯一持有 Provider）。
- D7 权限与范围：允许粗略位置进入主要功能；仅支持国内坐标偏移，不新增境外跳过逻辑（已实现：`CompatUtils.hasLocationPermission` 统一权限判断，Manifest 权限已收敛）。

## 已知陷阱

- `JAVA_HOME` 指向 JDK 25 时 Gradle 报 `Type T not present`，构建须使用 JDK 17（与 CI 一致）。
- 缺少 `local.properties` 会在配置阶段失败（单测同样受影响）；本地可用占位 `MAPS_API_KEY` / `MAPS_SAFE_CODE` 临时通过配置。
- `res/values/design_tokens.xml` 为布局与样式依赖的设计令牌基座，缺失将触发资源链接失败（`ui_* not found`），不得剔除或忽略。
- 注释剥离须按词法跳过字符串字面量与通配符（URL 中的 `//`、`lib/armeabi/**`）；资源删除须以 lint `UnusedResources` 叠加全仓引用核查为准，并确认无 `getIdentifier` 动态引用。
- `.gitignore` 不作用于已跟踪文件，已入库的 `.DS_Store` 等需 `git rm --cached` 方生效；当前忽略 `.workbuddy/`、`ARCHITECTURE_REVIEW.md`、`.DS_Store`、`Thumbs.db`。
- 仓库已迁移至 `https://github.com/Xieansecn/GoGoGo.git`；本地与远端仅保留 `main` 单分支，本地 `main` 已绑定 `origin/main` 上游跟踪（`git status -sb` 应显示 `## main...origin/main`），推送使用 `git push origin main`。
- CI 与本地构建分工：工作流只监听 `main`，`master` 已删除；签名配置与本地签名产物保持上游默认，不要改动签名或 `local.properties`。
- 百度地图/定位 SDK 只能在用户同意协议后由 `BaiduSdkInitializer.ensureInitialized(context)` 懒初始化；禁止在 `GoApplication.onCreate` 调用 `SDKInitializer.initialize`，新页面/服务使用 SDK 前必须先 `ensureInitialized`（未同意时返回 false）。
- 模拟位置权限预检只能走只读的 `CompatUtils.isMockLocationAllowed(context)`（AppOps `mock_location`）；界面层禁止调用 `LocationManager.addTestProvider` / `removeTestProvider` / `setTestProviderEnabled`，它们只属于 `MockLocationGateway`（由 `ServiceGo` 持有，实现 `LocationInjector`）；Provider 健康状态由 `ProviderHealth` 聚合（HEALTHY/DEGRADED/FAILED）并在通知栏标识降级/失败。
- 数据库 `onUpgrade` 已改为抛 `IllegalStateException` 阻断破坏性升级；任何 `DB_VERSION` 提升都必须同时提供迁移方案，禁止 `DROP TABLE` 与 `fallbackToDestructiveMigration`。
- 历史记录有效期只接受 `HistoryRetentionPolicy`（1～3650 天，非法值回退 7 天）；日志配置统一经 `GoApplication.applyLogConfig(context, logOff)`，关闭时级别为 `LogLevel.NONE` 且不建文件 printer；禁止在日志中输出经纬度明文。
- `provider_paths.xml` 仅暴露 `external-files-path` 的 `Logs/` 与 `Updates/` 两个子目录，禁止恢复根路径或重复节点；分享文本 MIME 必须为 `text/plain`；Baidu jar 仅由 `fileTree` 声明，不得重复 `implementation files(...)`。
- 坐标解析统一走 `GeoPoint.parse(lngText, latText)`（校验有限值与范围）；`MapUtils.wgs2bd09` 第一参数是经度，优先使用 `wgs2bd09(GeoPoint)` 重载避免参数颠倒。
- 轨迹速度唯一上下限在 `RouteEngine.MIN_SPEED_MPS/MAX_SPEED_MPS`（0.5~30 m/s），持久化与 UI 只能引用 `RouteEngine.normalizeSpeedMps`，不得再定义第二套常量；`MockSessionSnapshot.revision` 在每次状态变化时严格递增，路线点列表共享不可变引用（禁止在快照构造中复制整表）。
- 更新检查固定指向 `xieansecn/GoGoGo`（`MainActivity.UPDATE_GITHUB_OWNER/REPO`）；版本比较只能用 `UpdateVersion`（禁止 `contains`），资产须唯一匹配 `Go_<版本>_arm64-v8a_release.apk` 与同名 `.sha256`，状态机与下载信息持久化在 `UpdateRepository`（`UpdateRepository.State`）；下载完成接收器必须以 `exported=false` 注册并校验 `EXTRA_DOWNLOAD_ID` 与 `STATUS_SUCCESSFUL` 后才允许安装；安装前由后台线程校验包名、签名证书 SHA-256 与本应用一致（`verifyDownloadedApk`）并比对远端 `.sha256`（`verifyApkSha256` / `DigestUtils`）。
- 数据层统一经 `HistoryRepository` / `SearchHistoryRepository` / `RouteLibraryRepository` 访问 Room 单库 `gogogo.db`，构造仓储不触发 IO；页面读写必须提交到 `AppExecutors.io()` 并在 `AppExecutors.main()` 回主线程，禁止在主线程直接访问 Room（`AppDatabaseProvider` 已禁用 `allowMainThreadQueries`）。
- 旧三库（`HistoryLocation.db` / `HistorySearch.db` / `RouteHistory.db`）由 `LegacyDataMigrator` 在 `AppDatabaseProvider.get()` 首次调用时以只读方式导入 `gogogo.db`，数据与 `migration_state` 同事务提交，提交成功后旧库改名为 `.legacy.bak`；迁移在后台线程触发，不要把仓储查询改回主线程，否则会阻塞或触发 Room 线程检查。
- `MockSessionStateMachine.applyJoystickDelta` 对经度做 ±180° 归一化、纬度钳制在 ±90°；`SnapshotRevisionGuard.shouldAccept(epoch, revision, health)` 允许同一 revision 下仅 Provider 健康状态变化时再分发一次。

## 已知边界

- 应用依赖 Android 的模拟位置接口，通常无需 Root；实际效果受系统定位策略、坐标系、缓存与目标应用逻辑影响。
- 百度地图与定位能力依赖有效的 AK 及包名 / 签名绑定。
- 仅支持 `arm64-v8a`，构建配置中已排除其他 ABI。
- 当前 `targetSdk = 34`；`libindoor.so` 的 ELF LOAD 对齐仍为 4 KB，升级 `targetSdk` / 接入 16 KB 页大小前需先取得支持 16 KB 对齐的百度 LBS SDK 版本并在真机/模拟器回归。
