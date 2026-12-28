<small style="color: #999;">账号拥有者正在拥抱AI中...</small>
# 模拟殖民地: 繁荣
这是一款基于 MineColonies 的 Minecraft Java 1.21.1 NeoForge 附属模组。当前版本提供模组入口、依赖配置和开发环境，尚未加入可游玩的内容。后续根据完成程度决定是否适配多个版本

## 构建

使用 64 位 JDK 21，将 `JAVA_HOME` 指向该 JDK。首次构建需要联网下载 Gradle、Minecraft 开发文件及模组依赖。用 IntelliJ IDEA 打开包含 `settings.gradle` 的目录，选择 Gradle Wrapper，并将 Gradle JVM 设为 JDK 21。至于能不能行我也不知道，你自己找个AI问一下
| 操作 | Windows PowerShell | macOS / Linux |
| --- | --- | --- |
| 构建 | `.\gradlew.bat build` | `./gradlew build` |
| 启动开发客户端 | `.\gradlew.bat runClient` | `./gradlew runClient` |
| 启动开发专服 | `.\gradlew.bat runServer` | `./gradlew runServer` |
| 生成数据 | `.\gradlew.bat runData` | `./gradlew runData` |

产物位于 `build/libs/`。开发环境自动解析 MineColonies、Structurize、BlockUI、Domum Ornamentum 和 MultiPiston。打包时这些依赖保持独立。开发所用版本见 [gradle.properties](gradle.properties)。

## 模组内容
该模组旨在将模拟殖民地变成以多据点分工，商路分配资源的方式。并尝试解决过去模拟殖民地存在的繁杂与神秘寻路带来的低效率问题。

## 开发目录

构建产物和运行数据分别位于工程内的 `build/` 和 `run/`。移动工程后请在 IDEA 中重新加载 Gradle 项目，在 Gradle 面板中运行 `runClient` 或 `runServer`。Windows 工程路径含 U+200C 时，插件会停用自动生成的 Application 配置，避免 IDEA 展开短路径后找不到 `MinecraftServer.class`。旧配置可能仍在列表中，请使用 Gradle 任务。数据生成使用 `runData`。Windows 下若目录名包含零宽字符 U+200C，需要磁盘支持 8.3 短文件名。

## 许可证

本项目使用 [GNU GPL 3.0](LICENSE)（`GPL-3.0-only`）。各独立依赖沿用各自的许可证。
