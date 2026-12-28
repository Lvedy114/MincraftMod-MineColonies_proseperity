# 模拟殖民地: 繁荣

基于 MineColonies 的 Minecraft Java 1.21.1 NeoForge 附属模组。当前版本提供模组入口、依赖配置和开发环境，尚未加入可游玩的内容。

## 构建

使用 64 位 JDK 21，将 `JAVA_HOME` 指向该 JDK。首次构建需要联网下载 Gradle、Minecraft 开发文件及模组依赖。用 IntelliJ IDEA 打开包含 `settings.gradle` 的目录，选择 Gradle Wrapper，并将 Gradle JVM 设为 JDK 21。

| 操作 | Windows PowerShell | macOS / Linux |
| --- | --- | --- |
| 构建 | `.\gradlew.bat build` | `./gradlew build` |
| 启动开发客户端 | `.\gradlew.bat runClient` | `./gradlew runClient` |
| 启动开发专服 | `.\gradlew.bat runServer` | `./gradlew runServer` |
| 生成数据 | `.\gradlew.bat runData` | `./gradlew runData` |

产物位于 `build/libs/`。开发环境自动解析 MineColonies、Structurize、BlockUI、Domum Ornamentum 和 MultiPiston。打包时这些依赖保持独立。开发所用版本见 [gradle.properties](gradle.properties)。

## 工程布局

- `src/main/java` 存放模组入口、核心接口、服务端业务与兼容代码。客户端专有代码放入 `client` 子包。
- `src/main/templates/META-INF/neoforge.mods.toml` 定义模组信息和加载依赖。
- `src/main/resources/assets/minecolonies_prosperity` 存放客户端资源。
- `src/main/resources/data/minecolonies_prosperity` 存放服务端数据。
- `src/generated/resources` 接收生成的数据。运行环境、缓存和构建产物均不纳入版本控制。
