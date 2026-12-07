// Built once per Minecraft version (see settings.gradle.kts). Per-version values live in
// versions/<version>/gradle.properties: fabric_version and mc_dep.
plugins {
    id("java")
    id("dev.kikugie.loom-back-compat")
}

val mcVersion = sc.current.version
val javaTarget = if (sc.current.parsed >= "26.1") 25 else 21

version = "${property("mod_version")}+$mcVersion"
group = "vantage"
base.archivesName = "vantage"

java {
    sourceCompatibility = JavaVersion.toVersion(javaTarget)
    targetCompatibility = JavaVersion.toVersion(javaTarget)
    // 26.x needs Java 25 to compile; Java 25 also builds the Java 21 versions (with release = 21)
    if (JavaVersion.current() < JavaVersion.VERSION_25) {
        toolchain.languageVersion = JavaLanguageVersion.of(25)
    }
}

repositories {
    maven("https://maven.fabricmc.net/")
}

dependencies {
    minecraft("com.mojang:minecraft:$mcVersion")
    loomx.applyMojangMappings() // official Mojang names on 1.21.x; 26.x needs no mappings
    modImplementation("net.fabricmc:fabric-loader:${property("loader_version")}")
    modImplementation("net.fabricmc.fabric-api:fabric-api:${property("fabric_version")}")
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release = javaTarget
}

tasks.processResources {
    val props = mapOf(
        "version" to project.version,
        "minecraft" to property("mc_dep"),
        "java" to javaTarget,
    )
    inputs.properties(props)
    filesMatching(listOf("fabric.mod.json", "vantage.mixins.json")) { expand(props) }
}

tasks.jar {
    from(rootProject.file("LICENSE")) { rename { "LICENSE_vantage" } }
    from(rootProject.file("THIRD_PARTY_NOTICES.md"))
}
