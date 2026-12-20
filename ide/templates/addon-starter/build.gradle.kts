plugins {
    kotlin("jvm") version "2.5.0"
}

group = "example.addon"
version = "1.0.0"

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
}

val kslJar = providers.gradleProperty("kslJar")
    .orElse("libs/KotlinScriptLoader-1.2.2.jar")

dependencies {
    compileOnly(files(kslJar))
    compileOnly("io.papermc.paper:paper-api:26.3.build.277-stable")
}

kotlin {
    jvmToolchain(25)
}
