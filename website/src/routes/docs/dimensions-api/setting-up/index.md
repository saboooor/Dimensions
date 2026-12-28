---
title: Setting up
date_created: 08-13-2022
last_updated: 12-27-2026
description: Compile a Java add-on against Dimensions and the Paper API
---

# Setting up

Create a Java 21 Gradle project with a Gradle wrapper. Make a `libs` folder in the project root and copy the Dimensions JAR from your server into it as `Dimensions.jar`. Use the same version for compilation and testing.

## Gradle setup

In `build.gradle.kts`, declare Dimensions and Paper as compile-only dependencies. The server supplies them at runtime. This example uses the Paper API version in the [example module](https://github.com/saboooor/Dimensions/tree/main/addons/example-addon).

```kotlin
plugins {
    java
}

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(21))
}

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
}

dependencies {
    compileOnly(files("libs/Dimensions.jar"))
    compileOnly("io.papermc.paper:paper-api:1.21-R0.1-SNAPSHOT")
}
```

Put Java source files under `src/main/java/` and the service descriptor under `src/main/resources/`. Run `./gradlew build` from the project root to create your add-on JAR in `build/libs/`.

Continue with [Creating an addon](/docs/dimensions-api/creating-an-addon/) or try the [complete example](/docs/dimensions-api/example-addon/).
