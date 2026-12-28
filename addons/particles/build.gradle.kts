plugins {
    java
}

dependencies {
    compileOnly(project(":"))
    compileOnly("io.papermc.paper:paper-api:1.21-R0.1-SNAPSHOT")

    testImplementation("org.junit.jupiter:junit-jupiter:5.12.2")
    testImplementation("org.mockito:mockito-core:5.20.0")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

configurations.testImplementation {
    extendsFrom(configurations.compileOnly.get())
}

tasks.test {
    inputs.files(rootProject.fileTree("bundle/addons/Particles") { include("*.yml") })
    mustRunAfter(":collectAddons")
    useJUnitPlatform()
}

tasks.jar {
    archiveFileName.set("Particles-4.0.0.jar")
}
