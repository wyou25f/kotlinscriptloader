import java.util.zip.ZipFile

plugins {
    kotlin("jvm") version "2.0.21"
    id("com.gradleup.shadow") version "9.4.2"
    id("org.jetbrains.kotlinx.kover") version "0.9.8"
}

group = "ru.privateserver"
version = "1.2.2"

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
    maven("https://repo.aikar.co/nexus/content/repositories/aikar/")
    maven("https://repo.extendedclip.com/releases/")
    maven("https://repo.essentialsx.net/releases/")
    maven("https://repo.codemc.io/repository/maven-public/")
    maven("https://jitpack.io")
    maven("https://maven.enginehub.org/repo/")
}

val kotlinScriptingVersion = "2.0.21"

// Paper downloads these dependencies into its library cache and exposes them to the plugin
// classloader. Use -PfatJar for an offline/self-contained build.
val fatJar = providers.gradleProperty("fatJar").map(String::toBoolean).getOrElse(true)
val kotlinLibraries = listOf(
    "org.jetbrains.kotlin:kotlin-stdlib:$kotlinScriptingVersion",
    "org.jetbrains.kotlin:kotlin-reflect:$kotlinScriptingVersion",
    "org.jetbrains.kotlin:kotlin-compiler-embeddable:$kotlinScriptingVersion",
    "org.jetbrains.kotlin:kotlin-scripting-common:$kotlinScriptingVersion",
    "org.jetbrains.kotlin:kotlin-scripting-jsr223:$kotlinScriptingVersion",
    "org.jetbrains.kotlin:kotlin-scripting-jvm:$kotlinScriptingVersion",
    "org.jetbrains.kotlin:kotlin-scripting-jvm-host:$kotlinScriptingVersion",
    "org.jetbrains.kotlin:kotlin-scripting-compiler-embeddable:$kotlinScriptingVersion",
    "org.jetbrains.kotlinx:kotlinx-coroutines-core-jvm:1.8.1",
    "org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3"
)

dependencies {
    compileOnly("com.destroystokyo.paper:paper-api:1.16.5-R0.1-SNAPSHOT")
    // Compile against the latest API in the supported 1.x family; Java 11 bytecode is runtime-tested on 1.12.2.
    implementation("net.kyori:adventure-api:4.10.1")
    implementation("net.kyori:adventure-text-minimessage:4.10.1")
    implementation("net.kyori:adventure-text-serializer-legacy:4.10.1")
    compileOnly("me.clip:placeholderapi:2.11.6")
    compileOnly("net.luckperms:api:5.5")
    compileOnly("net.essentialsx:EssentialsX:2.21.2") {
        // EssentialsX's own build currently publishes against the latest Paper API.
        // KSL compiles against the branch's explicit Paper baseline instead.
        exclude(group = "io.papermc.paper", module = "paper-api")
    }
    compileOnly("net.skinsrestorer:skinsrestorer-api:15.5.2")
    compileOnly("com.github.MilkBowl:VaultAPI:1.7") {
        exclude(group = "org.bukkit", module = "bukkit")
    }
    compileOnly("com.sk89q.worldedit:worldedit-bukkit:7.2.15") {
        exclude(group = "org.bukkit", module = "bukkit")
    }
    compileOnly("com.sk89q.worldguard:worldguard-bukkit:7.0.9") {
        exclude(group = "org.bukkit", module = "bukkit")
    }

    // Compile against Kotlin in both modes; only the fat build embeds it.
    kotlinLibraries.forEach { coordinates ->
        if (fatJar) implementation(coordinates) else compileOnly(coordinates)
    }

    implementation("com.zaxxer:HikariCP:5.1.0")
    implementation("org.xerial:sqlite-jdbc:3.46.1.3")
    implementation("org.tomlj:tomlj:1.1.1")
    implementation("org.mariadb.jdbc:mariadb-java-client:3.4.1")
    implementation("org.postgresql:postgresql:42.7.14")
    // Embedded and relocated: no separate NBTAPI plugin is required.
    implementation("de.tr7zw:item-nbt-api:2.16.1")

    testImplementation("com.destroystokyo.paper:paper-api:1.16.5-R0.1-SNAPSHOT")
    testImplementation("net.kyori:adventure-text-minimessage:4.10.1")
    testImplementation("net.kyori:adventure-text-serializer-legacy:4.10.1")
    testImplementation("net.kyori:adventure-api:4.10.1")
    testImplementation("it.unimi.dsi:fastutil:8.5.12")
    testImplementation("org.junit.jupiter:junit-jupiter:5.11.4")
    testImplementation("com.github.seeseemelk:MockBukkit-v1.16:1.5.2")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher:1.11.4")
    // The production artifact relies on Paper libraries; tests need Kotlin and scripting APIs
    // on both the test compilation and execution classpaths.
    kotlinLibraries.forEach { testImplementation(it) }
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(21))
    }
}

kotlin {
    jvmToolchain(21)
}

tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
    compilerOptions.jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11)
    compilerOptions.freeCompilerArgs.add("-Xjdk-release=11")
}

tasks.withType<org.gradle.api.tasks.compile.JavaCompile>().configureEach {
    options.release.set(11)
}

// Resolve optional integration APIs against the modern CI JDK while keeping the
// plugin's actual bytecode and declared server baseline on the branch's minimum.
// These are compile-only APIs; Paper itself remains pinned to the explicit baseline above.
configurations.matching {
    it.name in setOf("compileClasspath", "testCompileClasspath", "testRuntimeClasspath")
}.configureEach {
    attributes.attribute(
        org.gradle.api.attributes.java.TargetJvmVersion.TARGET_JVM_VERSION_ATTRIBUTE,
        21
    )
}

val librariesYaml = kotlinLibraries.joinToString(", ", "[", "]") { "\"$it\"" }
    .let { if (fatJar) "[]" else it }

tasks.processResources {
    filesMatching("plugin.yml") {
        expand("version" to project.version, "libraries" to librariesYaml)
    }
}

tasks.shadowJar {
    archiveClassifier.set(if (fatJar) "fat" else "")
    mergeServiceFiles()
    relocate("com.zaxxer.hikari", "ru.privateserver.ksl.libs.hikari")
    relocate("de.tr7zw.changeme.nbtapi", "ru.privateserver.ksl.libs.nbtapi")
    relocate("org.bstats", "ru.privateserver.ksl.libs.bstats")
}

val verifyShadowJar by tasks.registering {
    dependsOn(tasks.shadowJar)
    doLast {
        val jarFile = tasks.shadowJar.get().archiveFile.get().asFile
        check(jarFile.isFile) { "Shadow JAR was not produced: ${jarFile.absolutePath}" }
        ZipFile(jarFile).use { jar ->
            check(jar.getEntry("plugin.yml") != null) { "plugin.yml is missing from the Shadow JAR" }
            check(jar.getEntry("ru/privateserver/ksl/KotlinScriptLoaderPlugin.class") != null) {
                "KotlinScriptLoaderPlugin main class is missing from the Shadow JAR"
            }
            val requiredClasses = listOf(
                "ru/privateserver/ksl/KSLSoundEngineKt.class",
                "ru/privateserver/ksl/KSLSoundSpec.class",
                "ru/privateserver/ksl/KSLSoundSequence.class",
                "ru/privateserver/ksl/KSLSoundSequenceBuilder.class",
                "ru/privateserver/ksl/KSLAddonConfig.class",
                "ru/privateserver/ksl/libs/nbtapi/NBT.class",
                "ru/privateserver/ksl/nbt/KSLNBTView.class",
                "ru/privateserver/ksl/nbt/KSLNBTCompound.class",
                "ru/privateserver/ksl/api/KSLLogger.class",
                "ru/privateserver/ksl/api/KSLLogLevel.class",
                "ru/privateserver/ksl/api/KSLLoggerConfig.class",
                "ru/privateserver/ksl/api/KSLLoggingPolicy.class",
                "ru/privateserver/ksl/KSLValidationReportWriter.class",
                "ru/privateserver/ksl/KSLScriptValidationResult.class",
                "ru/privateserver/ksl/KSLDatabaseSession.class",
                "ru/privateserver/ksl/database/KSLDatabaseExecutionPolicy.class",
                "ru/privateserver/ksl/database/KSLDatabaseTransactions.class",
                "org/postgresql/Driver.class",
                "ru/privateserver/ksl/api/KSLTopic.class",
                "ru/privateserver/ksl/api/KSLServiceKey.class",
                "ru/privateserver/ksl/api/KSLTypedApiKt.class",
                "ru/privateserver/ksl/api/KSLReloadOutcome.class",
                "ru/privateserver/ksl/api/KSLReloadApiKt.class",
                "ru/privateserver/ksl/storage/KSLAtomicFileWriter.class",
                "ru/privateserver/ksl/nbt/KSLNBTEngine.class",
                "ru/privateserver/ksl/nbt/KSLNBTDocument.class",
                "ru/privateserver/ksl/nbt/KSLNBTLimits.class",
                "ru/privateserver/ksl/nbt/KSLNBTSnbtPolicy.class",
                "ru/privateserver/ksl/nbt/KSLNBTFiles.class",
                "ru/privateserver/ksl/std/csv/KslCsvOptions.class",
                "ru/privateserver/ksl/std/csv/KslCsvRow.class",
                "ru/privateserver/ksl/std/csv/KslCsvTable.class",
                "ru/privateserver/ksl/std/csv/KslCsvCodec.class",
                "ru/privateserver/ksl/std/csv/KslCsvFiles.class",
                "ru/privateserver/ksl/std/csv/KslCsvSchema.class",
                "ru/privateserver/ksl/std/csv/KslCsvSchemaBuilder.class",
                "ru/privateserver/ksl/std/csv/KslCsvColumn.class",
                "ru/privateserver/ksl/std/csv/KslCsvType.class",
                "ru/privateserver/ksl/std/csv/KslCsvIssue.class",
                "ru/privateserver/ksl/std/csv/KslCsvValidationResult.class",
                "ru/privateserver/ksl/std/csv/KslCsvNormalizationResult.class",
                "ru/privateserver/ksl/std/csv/KslCsvKt.class",
                "ru/privateserver/ksl/kslshu/KSLTaskScheduler.class",
                "ru/privateserver/ksl/kslshu/KSLTaskSchedulerRegistry.class",
                "ru/privateserver/ksl/kslshu/KSLTaskScope.class",
                "ru/privateserver/ksl/kslshu/KSLTaskSpec.class",
                "ru/privateserver/ksl/kslshu/KSLOfficialTaskScheduler.class",
                "ru/privateserver/ksl/automation/KSLAutomationAction.class",
                "ru/privateserver/ksl/automation/KSLAutomationActionRegistry.class",
                "ru/privateserver/ksl/automation/KSLAutomationContext.class",
                "ru/privateserver/ksl/automation/KSLAutomationEngine.class",
                "ru/privateserver/ksl/automation/KSLAutomationFormat.class",
                "ru/privateserver/ksl/automation/KSLAutomationReloadResult.class",
                "ru/privateserver/ksl/automation/KSLAutomationConfigParser.class",
                "ru/privateserver/ksl/KSLTabHook.class",
                "ru/privateserver/ksl/KSLSkinHook.class",
                "ru/privateserver/ksl/KSLVaultHook.class",
                "ru/privateserver/ksl/KSLAuthMeHook.class",
                "ru/privateserver/ksl/KSLSkriptHook.class",
                "ru/privateserver/ksl/KSLLuckPermsHook.class",
                "ru/privateserver/ksl/KSLWorldEditHook.class",
                "ru/privateserver/ksl/KSLWorldGuardHook.class",
                "ru/privateserver/ksl/KSLEssentialsHook.class",
                "ru/privateserver/ksl/hooks/KSLHookIds.class",
                "ru/privateserver/ksl/hooks/KSLPluginHook.class",
                "ru/privateserver/ksl/hooks/KSLHookReflectionCore.class",
                "ru/privateserver/ksl/hooks/KSLHookAliasesKt.class",
                "ru/privateserver/ksl/hooks/KSLTabHook.class",
                "ru/privateserver/ksl/hooks/KSLSkinHook.class",
                "ru/privateserver/ksl/hooks/KSLVaultHook.class",
                "ru/privateserver/ksl/hooks/KSLAuthMeHook.class",
                "ru/privateserver/ksl/hooks/KSLSkriptHook.class",
                "ru/privateserver/ksl/hooks/KSLLuckPermsHook.class",
                "ru/privateserver/ksl/hooks/KSLWorldEditHook.class",
                "ru/privateserver/ksl/hooks/KSLWorldGuardHook.class",
                "ru/privateserver/ksl/hooks/KSLEssentialsHook.class",
                "ru/privateserver/ksl/api/KSLApiProvider.class",
                "ru/privateserver/ksl/api/KSLPublicApiKt.class",
                "ru/privateserver/ksl/std/text/TextExtensionsKt.class",
                "ru/privateserver/ksl/std/math/MathExtensionsKt.class",
                "ru/privateserver/ksl/std/time/TimeExtensionsKt.class",
                "ru/privateserver/ksl/std/player/PlayerExtensionsKt.class",
                "ru/privateserver/ksl/std/inventory/InventoryExtensionsKt.class",
                "ru/privateserver/ksl/std/item/ItemExtensionsKt.class",
                "ru/privateserver/ksl/std/item/KSLCustomEnchantmentsKt.class",
                "ru/privateserver/ksl/std/item/KSLCustomEnchantManager.class",
                "ru/privateserver/ksl/std/item/KSLCustomEnchantBuilder.class",
                "ru/privateserver/ksl/std/item/KSLCustomEnchantment.class",
                "ru/privateserver/ksl/std/item/KSLItemBuilder.class",
                "ru/privateserver/ksl/std/component/ComponentExtensionsKt.class",
                "ru/privateserver/ksl/std/world/WorldExtensionsKt.class",
                "ru/privateserver/ksl/std/json/JsonExtensionsKt.class",
                "ru/privateserver/ksl/std/security/SecurityExtensionsKt.class",
                "ru/privateserver/ksl/std/security/KSLSecurity.class",
                "ru/privateserver/ksl/std/toml/KSLTomlCodec.class",
                "ru/privateserver/ksl/std/toml/TomlExtensionsKt.class",
                "ru/privateserver/ksl/std/StandardAliasesKt.class",
                "ru/privateserver/ksl/meslib2/MesLib2.class",
                "ru/privateserver/ksl/meslib2/MesLib2Info.class",
                "ru/privateserver/ksl/rt/KSLCache.class",
                "ru/privateserver/ksl/rt/KSLProfiler.class",
                "ru/privateserver/ksl/rt/KSLRuntimeScope.class",
                "ru/privateserver/ksl/api/KSLAddonScope.class",
                "ru/privateserver/ksl/mcp/KSLMcpServer.class",
                "ru/privateserver/ksl/mcp/KSLMcpProtocol.class",
                "ru/privateserver/ksl/mcp/KSLMcpSecurity.class",
                "ru/privateserver/ksl/database/postember/KSLPostemberClient.class",
                "ru/privateserver/ksl/database/postember/KSLPostemberResult.class",
                "ru/privateserver/ksl/database/postember/KSLPostemberException.class",
                "ru/privateserver/ksl/rt/kslrt.class"
            )
            val missing = requiredClasses.filter { jar.getEntry(it) == null }
            check(missing.isEmpty()) { "Required KSL API/stdlib classes are missing: ${missing.joinToString()}" }

            val kotlinClasses = jar.entries().asSequence().filter {
                it.name.startsWith("kotlin/") || it.name.startsWith("kotlinx/")
            }.map { it.name }.toList()
            if (fatJar) {
                check(jar.getEntry("kotlin/jvm/internal/Intrinsics.class") != null) {
                    "Fat JAR is missing Kotlin runtime classes"
                }
            } else {
                check(kotlinClasses.isEmpty()) {
                    "Thin JAR unexpectedly embeds Kotlin classes: ${kotlinClasses.take(10).joinToString()}"
                }
            }
            val descriptor = jar.getInputStream(jar.getEntry("plugin.yml")).bufferedReader().use { it.readText() }
            check(descriptor.contains(if (fatJar) "libraries: []" else "libraries: [")) {
                "plugin.yml libraries declaration does not match the selected JAR mode"
            }
        }
        logger.lifecycle("Verified ${if (fatJar) "fat" else "thin"} plugin JAR: ${jarFile.name} (${jarFile.length()} bytes)")
    }
}

val paperIntegrationSourceSet = sourceSets.create("paperIntegration") {
    // Keep the integration descriptor isolated from the production plugin.yml.
    java.setSrcDirs(listOf("src/paperIntegration/java"))
    resources.setSrcDirs(listOf("src/paperIntegration/resources"))
    compileClasspath += sourceSets.main.get().compileClasspath
}

tasks.register<org.gradle.jvm.tasks.Jar>("paperIntegrationPluginJar") {
    group = "verification"
    description = "Builds a tiny plugin that verifies KSL can enable on the legacy Paper runtime."
    dependsOn(paperIntegrationSourceSet.classesTaskName)
    from(paperIntegrationSourceSet.output)
    archiveFileName.set("KSLCompatIntegration.jar")
    destinationDirectory.set(layout.buildDirectory.dir("paper-integration"))
}

tasks.build {
    dependsOn(verifyShadowJar)
}

tasks.withType<org.gradle.api.tasks.testing.Test>().configureEach {
    useJUnitPlatform()
    reports {
        junitXml.required.set(true)
        html.required.set(true)
    }
    testLogging {
        events("passed", "skipped", "failed")
        showStandardStreams = true
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}

tasks.register("diagnoseBuild") {
    group = "help"
    description = "Prints the Java, Gradle, Kotlin and operating-system details used by this build."
    doLast {
        logger.lifecycle("KSL build environment")
        logger.lifecycle("  Gradle: ${gradle.gradleVersion}")
        logger.lifecycle("  Java: ${System.getProperty("java.version")}")
        logger.lifecycle("  Java home: ${System.getProperty("java.home")}")
        logger.lifecycle("  Kotlin plugin: $kotlinScriptingVersion")
        logger.lifecycle("  OS: ${System.getProperty("os.name")} ${System.getProperty("os.version")} (${System.getProperty("os.arch")})")
        logger.lifecycle("  Project: ${project.path} (${project.version})")
        logger.lifecycle("  Fat JAR: $fatJar")
    }
}


// A deliberately conservative baseline: the threshold is enforced, not merely reported.
// Raise this value as the test suite grows; do not count generated or external code as coverage.
kover {
    reports {
        verify {
            rule("Minimum project line coverage") {
                minBound(10)
            }
        }
    }
}

// Kover reports expose Kotlin line coverage after the same test run used by the quality gate.
tasks.matching { it.name == "koverHtmlReport" || it.name == "koverXmlReport" }.configureEach {
    dependsOn(tasks.test)
}

/**
 * Package-level audit row. Kept at script scope to avoid local-class codegen issues
 * in Gradle's Kotlin DSL task action.
 */
data class ComponentAuditRow(
    val packageName: String,
    val sourceFiles: Int,
    val testFiles: Int,
    val testCases: Int
)

fun componentPackageName(root: File, sourceFile: File): String =
    sourceFile.relativeTo(root).parentFile
        ?.invariantSeparatorsPath
        ?.replace("/", ".")
        .orEmpty()

/**
 * Every production Kotlin package must have a matching test package.
 * This is a package-level guard, not a claim that every method is covered;
 * use the Kover report for detailed line coverage.
 */
tasks.register("componentTestAudit") {
    group = "verification"
    description = "Checks that every production Kotlin package has matching tests and writes an audit report."

    doLast {
        val sourceRoot = file("src/main/kotlin")
        val testRoot = file("src/test/kotlin")
        val reportDirectory = layout.buildDirectory.dir("reports/quality").get().asFile
        reportDirectory.mkdirs()

        val sourceFiles = sourceRoot.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
        val testFiles = testRoot.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
        val testAnnotation = Regex("""(?m)^\s*@(?:org\.junit\.jupiter\.api\.)?(?:Test|ParameterizedTest|RepeatedTest|TestFactory)\b""")
        val testsByPackage = testFiles.groupBy { componentPackageName(testRoot, it) }
        val sourcePackages = sourceFiles.groupBy { componentPackageName(sourceRoot, it) }.toSortedMap()

        val rows = sourcePackages.map { entry ->
            val pkg = entry.key
            val packageTests = testsByPackage[pkg].orEmpty()
            var testCases = 0
            packageTests.forEach { testFile ->
                testCases += testAnnotation.findAll(testFile.readText()).count()
            }
            ComponentAuditRow(pkg, entry.value.size, packageTests.size, testCases)
        }
        val uncovered = rows.filter { row -> row.testFiles == 0 || row.testCases == 0 }

        val report = StringBuilder()
        report.appendLine("# KSL component test audit")
        report.appendLine()
        report.appendLine("Package-level test presence only. A package test does not prove every method is covered.")
        report.appendLine("Use the Kover HTML report for line-level coverage and inspect individual test cases.")
        report.appendLine()
        report.appendLine("| Production package | Source files | Test files | Test cases | Status |")
        report.appendLine("|---|---:|---:|---:|---|")
        rows.forEach { row ->
            val status = if (row.testFiles > 0 && row.testCases > 0) "COVERED" else "MISSING"
            report.appendLine("| `${row.packageName}` | ${row.sourceFiles} | ${row.testFiles} | ${row.testCases} | $status |")
        }
        report.appendLine()
        report.appendLine("**Summary:** ${rows.size - uncovered.size}/${rows.size} packages have test files with recognized JUnit test cases.")
        if (uncovered.isNotEmpty()) {
            report.appendLine()
            report.appendLine("## Packages without executable test cases")
            uncovered.forEach { row ->
                report.appendLine("- `${row.packageName}` (${row.sourceFiles} production files, ${row.testFiles} test files, ${row.testCases} recognized test cases)")
            }
        }

        reportDirectory.resolve("component-test-audit.md").writeText(report.toString())
        logger.lifecycle("Component test audit: ${rows.size - uncovered.size}/${rows.size} production packages have recognized JUnit test cases.")

        if (uncovered.isNotEmpty()) {
            throw GradleException(
                "Packages missing test files or recognized JUnit test cases: " +
                    uncovered.joinToString { row -> row.packageName } +
                    ". See build/reports/quality/component-test-audit.md"
            )
        }
    }
}
