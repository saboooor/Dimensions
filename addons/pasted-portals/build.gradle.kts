plugins {
    java
}

dependencies {
    compileOnly(project(":"))
    compileOnly("io.papermc.paper:paper-api:1.21-R0.1-SNAPSHOT")
    compileOnly("com.sk89q.worldedit:worldedit-bukkit:7.2.9")
    compileOnly("com.bgsoftware:SuperiorSkyblockAPI:2024.4")
    compileOnly("world.bentobox:bentobox:1.17.2-SNAPSHOT")
    compileOnly("com.iridium:IridiumSkyblock:4.1.5")

    // Use the server API classpath without resolving the optional plugins' runtime stacks.
    testImplementation(files(sourceSets.main.get().compileClasspath))
    testImplementation("org.junit.jupiter:junit-jupiter:5.12.2")
    testImplementation("org.mockito:mockito-core:5.20.0")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
}

tasks.jar {
    archiveFileName.set("PastedPortals-4.0.3.jar")
}
