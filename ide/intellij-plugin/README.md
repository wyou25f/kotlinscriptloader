# KSL IntelliJ IDEA plugin

The IntelliJ Platform plugin for Kotlin Script Loader. Version **1.2.2** adds a
local static preflight pass, dependency diagnostics, API typo checks, version
warnings, blocking-call warnings and addon-source checks. It does not add a
runtime dependency to the server.

## Build and install

Requirements: JDK 21 and Gradle.

```shell
./gradlew -p ide/intellij-plugin test buildPlugin
```

The ZIP is written under `ide/intellij-plugin/build/distributions/`. Install it
through **Settings → Plugins → ⚙ → Install Plugin from Disk**.

## Diagnostics

- **Missing dependencies:** checks imports for Paper/Spigot API, PlaceholderAPI
  and LuckPerms against root `build.gradle(.kts)` and
  `gradle/libs.versions.toml`. A quick action opens the Gradle build file so
  the developer can add the correct artifact and version.
- **Unknown KSL API calls:** checks calls through the explicit `KSL.api`
  receiver (or a variable explicitly typed as `KSLAPI`) against the public API
  catalog. This is deliberately conservative and is not full Kotlin resolution.
- **Deprecated and version-sensitive APIs:** flags known deprecated
  `PlayerChatEvent` usage and legacy Material constants when a modern
  Paper/Spigot target is declared.
- **Dynamic SQL:** warns when recognizable SQL passed to KSL database methods uses Kotlin string interpolation or concatenation. Prefer `?` placeholders with separate values; the check is conservative and does not attempt to resolve computed SQL variables.
- **Blocking async waits:** warns when KSL async database/reload futures are immediately blocked with `.get()` or `.join()`.
- **Analysis bounds:** files over 1,000,000 characters are explicitly marked as skipped rather than reported as clean. Gradle build configuration is cached by VFS modification stamps in project-owned user data, so it is released automatically when the IDE project closes.\n- **Java/Minecraft compatibility:** checks an explicitly configured Java toolchain/JVM target against the Paper/Spigot API version. For example, it warns when a 1.20.5+ target is configured with Java 17 instead of Java 21. It does not guess when no explicit target is declared.
- **Async thread-safety:** warns about common Bukkit/Paper player and world
  calls inside KSL `runAsync { }`, `afterAsync { }` and `repeatAsync { }`
  blocks. The quick fix wraps a standalone statement in `runSync { ... }` (declaration lines are excluded to preserve variable scope);
  review the resulting code and keep only Bukkit API work on the server thread.
- **Authoring safety:** warns about `Thread.sleep`, `runBlocking`, unconditional loops,
  manually created threads/executors and synchronous `KSLAPI.reloadScript` calls.
- **Structured logging:** completion suggests `scriptLogger`, `KSLLoggerConfig`,
  `KSLLogLevel`, logger methods, child categories and addon logger APIs.
- **Unstructured output:** bare `print/println` in KSL `.kts` scripts gets a local warning
  and a quick fix to replace the call with `scriptLogger().info(...)`.
- **Addon projects:** local preflight also analyzes Kotlin `.kt` files that reference
  KSL, in addition to server `.kts` scripts.
- **Preflight:** right-click a Kotlin `.kts` file and choose
  **KSL: Validate Current Script**. The action runs local static checks without
  compiling or executing the script and without connecting to a server.

## Limits and project setup

These checks are source-level heuristics, not a complete Kotlin type checker,
Gradle dependency resolver, Paper compatibility database or security sandbox.
They inspect only the current script and the root Gradle build files. A
dependency declared transitively or through a custom convention plugin may be
reported as missing. The plugin does not download artifacts, scan the server,
execute scripts, or connect to a live Minecraft server.

For full Kotlin type checking, member completion, KDoc and navigation, open
your addon as a Gradle project and declare the exact KSL JAR, Paper API and
optional plugin APIs used by the addon. The plugin's diagnostics complement
the Kotlin plugin; they do not replace a correctly configured classpath.
