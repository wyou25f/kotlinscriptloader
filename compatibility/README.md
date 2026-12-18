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

| Branch | Compile API baseline | KSL bytecode | Build JDK | Status |
|---|---|---:|---:|---|
| `main` | Paper 1.21.1 | 21 | 21 | Active |
| `compat/mc-1.16.5-1.21` | Paper 1.16.5 | 16 | 21 | Active; server Java depends on the selected Minecraft release |
| `compat/mc-1.18-plus` | Paper 1.18.2 | 17 | 21 | Active; newer server versions still need verification |

## Requested tracks under investigation

- **Java 8 / Minecraft 1.8+:** Java 8 is not valid for all of 1.8+. Paper's current table limits Java 8 to 1.7.10–1.11. This should be a bounded legacy branch such as `compat/mc-1.8-1.11-java8`, with bytecode 8 and an audit of every JDK API and dependency. KSL embeds the Kotlin compiler at runtime, so compiler runtime requirements matter too: [Kotlin 2.5.0 raises the compiler's minimum runtime JDK to 17](https://kotlinlang.org/docs/whatsnew25.html). The Java-8 branch must stay on a Kotlin compiler line that can itself run on Java 8, or split compilation/runtime responsibilities.
- **Minecraft 1.12.2+:** Paper 1.12–1.16.4 requires Java 11. This needs a separate bytecode-11 baseline, not a Java-8 branch.
- **LTS:** Java LTS releases are useful runtime targets, but Paper does not define a universal LTS label for Minecraft compatibility. KSL can maintain its own `compat/mc-lts` track after selecting exact Paper versions and a maintenance policy.
- **Minecraft 26.4+:** Paper's current documentation lists Java 25 for 26.1+. Paper's current API repository example uses `io.papermc.paper:paper-api:26.4.1.build.+` and a JDK 25 toolchain. An isolated prototype branch `compat/mc-26.4-plus-java25` has been created and its first CI build exposed API changes that are being adapted. It is not advertised as supported until the full test suite and JAR inspection pass. Kotlin and dependency upgrades must be tested together.

## Porting rules

1. Keep the public API source of truth on `main`.
2. Compare the compatibility branch against the merge base, not by copying the full `main` tree.
3. Port API and standard-library changes in small groups; keep Minecraft-specific adapters on their target branch.
4. Add or adapt tests for each port, including the oldest supported server API.
5. Build with the target bytecode and run the JAR inspection task.
6. Advertise a track only after its CI build and tests pass.

Use `scripts/compatibility-diff.sh main compat/mc-1.16.5-1.21` to produce a focused patch/report for public API, DSL and standard-library changes that exist on `main` since the common ancestor. The tool does not apply the patch automatically; review and adapt it for the target API.

The machine-readable profiles are in [targets.json](targets.json).
