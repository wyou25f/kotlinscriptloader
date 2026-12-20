plugins {
    kotlin("jvm") version "2.5.0"
}

group = "ru.example"
version = "1.0.0"

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:26.3.build.277-stable")
    compileOnly(files("../../build/libs/KotlinScriptLoader-1.0.0.jar"))
    implementation("org.jetbrains.kotlin:kotlin-stdlib:2.0.21")
}

java { toolchain { languageVersion.set(JavaLanguageVersion.of(21)) } }
kotlin { jvmToolchain(25) }

tasks.processResources {
    filesMatching("plugin.yml") { expand("version" to project.version) }
}
