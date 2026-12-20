# KSL compatibility tracks

This directory is the source of truth for compatibility planning. A branch is advertised as supported only after its dependency set, bytecode target, runtime Java requirement, tests and packaged JAR have been verified.

## Paper and Java runtime matrix

The current Paper documentation lists these server runtime requirements:

| Paper / Minecraft range | Minimum server Java |
|---|---:|
| 1.7.10–1.11 | 8 |
| 1.12–1.16.4 | 11 |
| 1.16.5 | 16 |
| 1.17–1.19 | 17 |
| 1.20–1.21.11 | 21 |
| 26.1+ | 25 |

Source: [PaperMC — Getting started / Requirements](https://docs.papermc.io/paper/getting-started/).

The class-file target and the Java version required by the Minecraft server are different facts. A KSL JAR compiled to bytecode 16 cannot run on Java 8 even if an older Minecraft server itself can run on Java 8.

## Active tracks

| Branch | Compile API baseline | KSL bytecode | Build JDK | Runtime verification |
|---|---|---:|---:|---|
| `main` | Paper 26.3 | 25 | 25 | Paper 26.3 NBT integration |
| `compat/mc-lts` | Paper 1.21.1 | 21 | 21 | Paper 1.21.1 and 1.21.11 NBT integration |
| `compat/mc-1.16.5-1.21` | Paper 1.16.5 | 16 | 21 | Unit/quality build and JAR inspection |
| `compat/mc-1.18-plus` | Paper 1.18.2 | 17 | 21 | Unit/quality build and JAR inspection |

The LTS label is KSL's own maintenance policy, not an official Minecraft or Paper guarantee. KSL keeps the 1.21.x line on Java 21 while `main` moves forward to Paper 26.3 on Java 25.

## Requested tracks under investigation

- **Java 8 / Minecraft 1.8–1.11:** This remains blocked. The source still depends on Bukkit APIs newer than this range, and the embedded Kotlin compiler and every runtime dependency must be checked against Java 8. The branch must use a Kotlin compiler line that can itself run on Java 8; Kotlin 2.5.0 is not suitable for that runtime.
- **Minecraft 1.12.2–1.16.4 / Java 11:** An experimental branch `compat/mc-1.12.2-1.16.4-java11` exists. It emits Java 11 bytecode and compiles against the Paper 1.16.5 API while runtime compatibility with Paper 1.12.2 is being tested. This is deliberately not listed as supported: the 1.12 API lacks several Bukkit features used by the current source, so a successful compile alone would not prove compatibility.
- **Minecraft LTS:** The `compat/mc-lts` maintenance branch is selected and its CI matrix has passed on Paper 1.21.1 and 1.21.11, both with Java 21. KSL will keep this line conservative and accept only reviewed backports from `main`.
- **Minecraft 26.4+:** The isolated branch `compat/mc-26.4-plus-java25` now passes its unit/quality suite, real-Paper NBT integration on Paper 26.4.1, and JAR inspection using Java 25. This is a verified prototype, not yet a blanket certification of every KSL feature or every 26.4 patch release.

## Porting rules

1. Keep the public API source of truth on `main`.
2. Compare the compatibility branch against the merge base, not by copying the full `main` tree.
3. Port API and standard-library changes in small groups; keep Minecraft-specific adapters on their target branch.
4. Add or adapt tests for each port, including the oldest supported server API.
5. Build with the target bytecode and run the JAR inspection task.
6. Run an integration test on the actual Paper server line before advertising runtime support.
7. Advertise a track only after its CI build, tests and packaged JAR pass.

Use `scripts/compatibility-diff.sh main compat/mc-1.16.5-1.21` to produce a focused patch/report for public API, DSL and standard-library changes that exist on `main` since the common ancestor. The tool does not apply the patch automatically; review and adapt it for the target API.

The machine-readable profiles are in [targets.json](targets.json).
