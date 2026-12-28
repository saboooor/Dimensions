import java.util.zip.ZipFile

plugins {
    java
    id("com.diffplug.spotless") version "8.7.0" apply false
}

group = "me.xxastaspastaxx"
version = "4.0.3"

java {
    withSourcesJar()
}

// The local implementation is needed to compile the plugin, but is not part of its public sources.
val privateSource = "Oogabooga.java"
val publicSources = tasks.named<Jar>("sourcesJar") {
    exclude("**/$privateSource")
}

val verifyPublicSources by tasks.registering {
    group = "verification"
    description = "Checks that the source archive omits local-only implementation files."
    val excludedName = privateSource
    val archive = publicSources.flatMap { it.archiveFile }
    inputs.file(archive)
    doLast {
        ZipFile(archive.get().asFile).use { jar ->
            check(jar.entries().asSequence().none { it.name.substringAfterLast('/') == excludedName }) {
                "Private source found in ${jar.name}"
            }
        }
    }
}

tasks.check { dependsOn(verifyPublicSources) }

// Repositories are configured globally in the allprojects block below

dependencies {
    compileOnly("io.papermc.paper:paper-api:1.21-R0.1-SNAPSHOT")
    compileOnly("com.github.retrooper:packetevents-spigot:2.12.0")

    testImplementation("org.junit.jupiter:junit-jupiter:5.12.2")
    testImplementation("org.mockito:mockito-core:5.20.0")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

configurations.testImplementation {
    extendsFrom(configurations.compileOnly.get())
}

tasks.test {
    useJUnitPlatform()
}

allprojects {
    apply(plugin = "com.diffplug.spotless")

    pluginManager.withPlugin("java") {
        java {
            toolchain.languageVersion.set(JavaLanguageVersion.of(21))
        }

        val descriptor = when (project.name) {
            "dimensions-bungee" -> "plugin.yml"
            "dimensions-velocity" -> "velocity-plugin.json"
            rootProject.name -> null
            else -> "META-INF/services/me.xxastaspastaxx.dimensions.addons.DimensionsAddon"
        }
        if (descriptor != null) {
            val archive = tasks.named<Jar>("jar").flatMap { it.archiveFile }
            val verifyPluginDescriptor by tasks.registering {
                group = "verification"
                description = "Checks the plugin descriptor and add-on providers in the finished archive."
                inputs.file(archive)
                doLast {
                    ZipFile(archive.get().asFile).use { jar ->
                        val entry = jar.getEntry(descriptor)
                        check(entry != null && entry.size > 0) {
                            "Missing or empty $descriptor at the root of ${jar.name}"
                        }
                        if (descriptor.startsWith("META-INF/services/")) {
                            val providers = jar.getInputStream(entry).bufferedReader().useLines { lines ->
                                lines.map { it.substringBefore('#').trim() }.filter { it.isNotEmpty() }.toList()
                            }
                            check(providers.isNotEmpty()) { "No providers in ${jar.name}" }
                            providers.forEach { provider ->
                                check(jar.getEntry(provider.replace('.', '/') + ".class") != null) {
                                    "Provider $provider is missing from ${jar.name}"
                                }
                            }
                        }
                    }
                }
            }
            tasks.named("check") { dependsOn(verifyPluginDescriptor) }
        }
    }

    repositories {
        mavenCentral()
        maven {
            name = "papermc"
            url = uri("https://repo.papermc.io/repository/maven-public/")
        }
        maven {
            name = "jitpack"
            url = uri("https://jitpack.io")
        }
        maven {
            name = "enginehub"
            url = uri("https://maven.enginehub.org/repo/")
        }
        maven {
            name = "bg-software"
            url = uri("https://repo.bg-software.com/repository/api/")
        }
        maven {
            name = "codemc"
            url = uri("https://repo.codemc.org/repository/maven-public/")
        }

        maven {
            name = "lumine"
            url = uri("https://mvn.lumine.io/repository/maven-public/")
        }
        maven {
            name = "oraxen"
            url = uri("https://repo.oraxen.com/releases/")
        }
        maven {
            name = "iridiumdevelopment"
            url = uri("https://nexus.iridiumdevelopment.net/repository/maven-releases/")
        }
        maven {
            name = "placeholderapi"
            url = uri("https://repo.extendedclip.com/content/repositories/placeholderapi/")
        }
        maven {
            name = "placeholderapi-releases"
            url = uri("https://repo.extendedclip.com/releases/")
        }
        maven {
            name = "helpchat"
            url = uri("https://repo.helpch.at/releases")
        }
        maven {
            name = "spigot"
            url = uri("https://hub.spigotmc.org/nexus/content/repositories/snapshots/")
        }
        maven {
            name = "bungeecord"
            url = uri("https://oss.sonatype.org/content/repositories/snapshots")
        }
    }

    configure<com.diffplug.gradle.spotless.SpotlessExtension> {
        java {
            // Shared proxy sources are compiled by both adapters, but formatted just once.
            when (project.name) {
                rootProject.name -> target("src/**/*.java", "addons/proxy-common/src/**/*.java")
                "dimensions-bungee", "dimensions-velocity" -> target("src/**/*.java")
            }
            trimTrailingWhitespace()
            endWithNewline()
            targetExclude("**/build/**", "**/target/**", "**/bin/**", "**/$privateSource")
            googleJavaFormat("1.35.0").reflowLongStrings()
        }
    }

    tasks.withType<JavaCompile> {
        options.encoding = "UTF-8"
        options.compilerArgs.addAll(listOf("-parameters", "-Xlint:deprecation"))
    }
}

tasks.processResources {
    val pluginVersion = project.version.toString()
    inputs.property("pluginVersion", pluginVersion)
    filesMatching("paper-plugin.yml") { expand("version" to pluginVersion) }
}

tasks.jar {
    archiveFileName.set("dimensions-${project.version}.jar")
}

val collectAddons = tasks.register<Copy>("collectAddons") {
    group = "build"
    description = "Collects add-on JARs into bundle/addons"
    into(layout.settingsDirectory.dir("bundle/addons"))
    duplicatesStrategy = DuplicatesStrategy.FAIL
}

val demoAddonProjects = setOf("worldguard-flags", "patreoncosmetics", "horizontal-portals", "force-link")

val collectDemoAddons = tasks.register<Copy>("collectDemoAddons") {
    group = "build"
    description = "Collects demo add-on JARs into bundle-demo/addons"
    into(layout.settingsDirectory.dir("bundle-demo/addons"))
    duplicatesStrategy = DuplicatesStrategy.FAIL
}

val pluginBinary = tasks.jar.flatMap { it.archiveFile }
val bundleEntries = objects.listProperty(String::class.java).apply {
    add("INSTALL.md")
    add("LICENSE")
    add(pluginBinary.map { "server/plugins/${it.asFile.name}" })
}

val bundleZip = tasks.register<Zip>("bundleZip") {
    group = "build"
    description = "Packages the plugin and optional extensions separately for server installation"
    archiveClassifier.set("bundle")
    destinationDirectory.set(layout.buildDirectory.dir("distributions"))
    duplicatesStrategy = DuplicatesStrategy.FAIL
    isReproducibleFileOrder = true
    isPreserveFileTimestamps = false
    from("bundle/INSTALL.md", "LICENSE")
    from(pluginBinary) { into("server/plugins") }
}

// A module's build/libs may also contain sources, previous versions or unrelated local JARs.
subprojects.forEach { addon ->
    addon.pluginManager.withPlugin("java") {
        val binary = addon.tasks.named<Jar>("jar").flatMap { it.archiveFile }
        val directory = when (addon.name) {
            "dimensions-bungee" -> "proxy/bungeecord"
            "dimensions-velocity" -> "proxy/velocity"
            "example-addon" -> "examples"
            else -> "optional/Addons"
        }
        bundleEntries.add(binary.map { "$directory/${it.asFile.name}" })
        bundleZip.configure { from(binary) { into(directory) } }
        collectAddons.configure { from(binary) }
        if (addon.name in demoAddonProjects) {
            collectDemoAddons.configure { from(binary) }
        }
    }
}

val verifyBundle by tasks.registering {
    group = "verification"
    description = "Checks that the install ZIP contains only the expected binaries and documents"
    val archive = bundleZip.flatMap { it.archiveFile }
    val expected = bundleEntries
    inputs.file(archive)
    inputs.property("expected", expected)
    doLast {
        ZipFile(archive.get().asFile).use { zip ->
            val files = zip.entries().asSequence().filterNot { it.isDirectory }.map { it.name }.toList()
            val names = expected.get()
            check(files.sorted() == names.sorted()) {
                "Wrong bundle contents. Missing ${names - files}, unexpected ${files - names}"
            }
        }
    }
}

tasks.check { dependsOn(verifyBundle) }

tasks.assemble {
    dependsOn(collectAddons, collectDemoAddons, bundleZip)
}

