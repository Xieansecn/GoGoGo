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
    database/                位置、搜索历史与轨迹存储
    utils/                   地图、通用、系统兼容与分享工具
  src/main/res/              布局、字符串、图标等资源
  src/test/、src/androidTest/ 测试
  libs/                      百度地图等本地 jar
docs/                        文档索引与图片资源
  README.md                  文档目录说明
  images/                    README 与文档使用的图片
keystore/                    签名文件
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
- CI（`.github/workflows/build-check.yml`）在 JDK 17 上执行 `./gradlew build`。
- 发布工作流（`build-release.yml`）由 tag 或手动触发，执行 `assembleRelease` 并重新签名。
- 修改代码后至少运行与改动相关的构建或测试，不要提交 `build/`、`.gradle/` 下的产物。

## 配置与签名

- `local.properties`（不纳入版本控制）需提供百度地图密钥：

  ```properties
  MAPS_API_KEY=...
  MAPS_SAFE_CODE=...
  ```

  由 `secrets-gradle-plugin` 读取；CI 通过仓库 Secrets 注入。
- 修改包名后，必须同步更新 `MAPS_SAFE_CODE` 中的包名，并在百度地图控制台更新 AK 的包名绑定；否则地图与定位不可用。
- `app/build.gradle` 中的 debug / release 签名配置引用 `keystore/GoGoGo.jks`，当前口令与别名写在构建脚本内；不要在文档或提交信息中扩散这些值。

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

## 已知边界

- 应用依赖 Android 的模拟位置接口，通常无需 Root；实际效果受系统定位策略、坐标系、缓存与目标应用逻辑影响。
- 百度地图与定位能力依赖有效的 AK 及包名 / 签名绑定。
- 仅支持 `arm64-v8a`，构建配置中已排除其他 ABI。
