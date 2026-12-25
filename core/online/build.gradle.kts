plugins {
    id("org.jetbrains.kotlin.jvm")
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}

dependencies {
    api(project(":core:engine"))
    testImplementation("junit:junit:4.13.2")
}

// Haqiqiy internetdagi serverlar bilan sinov faqat so'ralganda: gradle :core:online:test -Plive
tasks.withType<Test>().configureEach {
    systemProperty("live", project.hasProperty("live").toString())
    testLogging { showStandardStreams = project.hasProperty("live") }
    maxHeapSize = "1g"
}
