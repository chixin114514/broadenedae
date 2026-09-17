# Broadened AE — Forge 1.20.1

同一模组的 Forge 目标：**Minecraft 1.20.1 / Forge 47.4.16 / Java 17**。

> 依赖 AE2 15.4.10 · 万能样板功能需要 GTCEu + LDLib

## 构建

```bash
./gradlew.bat build
```

产物：`build/libs/Broadened-AE-<version>-forge1.20.1.jar`。

`forge-1.20.1/` 与 `neoforge-1.21.1/` 共享同一个 `mod_version`，`build` 会通过 `checkVersionSync` 校验两边一致（单独取出本目录构建时只会警告）。

### 依赖 jar 放置

| 目录 | 放什么 |
|------|--------|
| `libs/` | AE2（`appliedenergistics2-forge-15.4.10.jar`）、GuideMe（`guideme-20.1.14.jar`） |
| `compat-libs/` | GTCEu、LDLib、JEI、GTLCore、GTMThings、ExtendedAE、ExtendedAE+ |

也可以用 `-Pbroadenedae.compatModsDir=<整合包 mods 目录>` 指向真实实例的 mods 目录：

```bash
./gradlew.bat build -Pbroadenedae.compatModsDir="D:/path/to/instance/mods"
```

`libs/` 与 `compat-libs/` 里的 jar 不会提交到仓库（见 `.gitignore`）。

## 开发运行

`runClient` / `runServer` / `runData` 使用 ForgeGradle 的 `run/`、`run-data/` 目录。dev 运行所需的第三方模组从 `compat-libs/`（或 `-Pbroadenedae.compatModsDir` 指向的实例）解析。
