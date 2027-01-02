# 文档目录

本目录存放影梭的文档资源。用户功能说明以根目录 [README.md](../README.md) 为准。

## 文档索引

| 文档 | 内容 |
| --- | --- |
| [README.md](../README.md) | 中文主文档：功能、安装、权限配置与问题反馈 |
| [README.en.md](../README.en.md) | 英文入口，链接回中文主文档 |
| [AGENTS.md](../AGENTS.md) | 开发与协作约定：结构、构建、配置、文档规则 |
| [SECURITY.md](../SECURITY.md) | 安全策略与漏洞报告流程 |
| [CODE_OF_CONDUCT.md](../CODE_OF_CONDUCT.md) | 社区行为准则 |
| [LICENSE](../LICENSE) | GPL-3.0-only |

## 图片资源

`images/` 存放 README 与文档使用的图片资源：

| 文件 | 状态 | 用途 |
| --- | --- | --- |
| `map.jpg` | 当前使用 | `README.md` 地图主界面展示 |
| `joystick.jpg` | 当前使用 | `README.md` 悬浮摇杆展示 |
| `quick-start.png` | 当前使用 | `README.md` 首次使用权限与启动步骤 |
| `LOGO.png` | 当前使用 | `README.en.md` 应用标识 |
| `gps.png`、`network.png`、`passive.png`、`search_history.jpg` | 历史保留 | 旧版文档截图留存 |
| `feature-overview.png`、`route-workflow.png` | 历史保留 | 历史概念图留存，当前代码未包含对应线路等功能，主文档未引用 |

## 维护约定

- 新增文档放在本目录，并在上表登记。
- 图片统一存放在 `images/`，文档中使用相对路径引用。
- 修改文档时保留原意，不虚构功能、版本或支持范围；事实性内容以仓库当前代码与配置为准。
- 每次新增/删改功能，或调整 SDK 版本、权限声明及服务配置时，须同步检查并更新 `README.md`、`docs/README.md` 与 `AGENTS.md`，避免文档与源码脱节。
