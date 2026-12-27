plugins {
    java
}

dependencies {
    compileOnly(project(":"))
    compileOnly("io.papermc.paper:paper-api:1.21-R0.1-SNAPSHOT")
    compileOnly("com.github.LoneDev6:api-itemsadder:3.4.1d")
    compileOnly("io.th0rgal:oraxen:1.163.0") {
        isTransitive = false
    }
    compileOnly(files("libs/CustomItemsAPI_PLACEHOLDER.jar"))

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

tasks.jar {
    archiveFileName.set("CustomLighter-4.0.0.jar")
}
