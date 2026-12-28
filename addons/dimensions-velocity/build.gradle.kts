plugins {
    java
}

sourceSets.main {
    java.srcDir("../proxy-common/src/main/java")
}

dependencies {
    compileOnly("com.velocitypowered:velocity-api:3.1.1")

    testImplementation(files(sourceSets.main.get().compileClasspath))
    testImplementation("org.junit.jupiter:junit-jupiter:5.12.2")
    testImplementation("org.mockito:mockito-core:5.20.0")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
}

tasks.jar {
    archiveFileName.set("DimensionsVelocity-4.0.1.jar")
}
