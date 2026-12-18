# KSL compatibility tracks

This directory is the source of truth for compatibility planning. A branch is advertised as supported only after its own dependency set, bytecode target, runtime Java requirement, tests and packaged JAR have been verified.

## Active tracks

| Branch | Compile API baseline | KSL bytecode | Build JDK | Status |
|---|---|---:|---:|---|
| `main` | Paper 1.21.1 | 21 | 21 | Active |
| `compat/mc-1.16.5-1.21` | Paper 1.16.5 | 16 | 21 | Active |
| `compat/mc-1.18-plus` | Paper 1.18.2 | 17 | 21 | Active; newer server versions still need verification |

The class-file target and the Java version required by the Minecraft server are different facts. For example, a plugin built for bytecode 16 cannot run on Java 8 even if an older Minecraft server itself can run on Java 8.

## Requested tracks under investigation

- **Java 8 / Minecraft 1.8+:** one branch cannot honestly promise Java 8 across all modern Minecraft versions. The Java-8 track must stop before upstream server requirements move to newer Java, and KSL's own bytecode and JDK API usage must be audited down to Java 8.
- **Minecraft 1.12.2+:** define a tested upper bound instead of using an unverified open-ended . Paper/Spigot API signatures and Java requirements change across this range.
- **LTS:** Java has LTS releases, but Minecraft/Paper does not provide one universal LTS compatibility label for KSL. The exact server versions to maintain must be recorded in the track manifest before a branch is advertised as LTS.
- **Minecraft 26.4+:** first verify that the Paper API for the target release is published, then confirm the required JDK, Kotlin/JVM target, dependency coordinates and API changes. The branch must not be created from a newer source tree and labelled supported before it builds.

## Porting rules

1. Keep the public API source of truth on `main`.
2. Compare the compatibility branch against the merge base, not by copying the full `main` tree.
3. Port API and standard-library changes in small groups; keep Minecraft-specific adapters on their target branch.
4. Add or adapt tests for each port, including the oldest supported server API.
5. Build with the target bytecode and run the JAR inspection task.
6. Advertise a track only after its CI build and tests pass.

Use `scripts/compatibility-diff.sh main compat/mc-1.16.5-1.21` to produce a focused patch/report for public API, DSL and standard-library changes that exist on `main` since the common ancestor. The tool does not apply the patch automatically; review and adapt it for the target API.

The machine-readable profiles are in [targets.json](targets.json).
