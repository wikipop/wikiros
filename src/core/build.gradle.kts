plugins {
    id("org.jetbrains.kotlin.jvm")
}

kotlin {
    jvmToolchain(25)
}

dependencies {
    // Both come with the IDE
    compileOnly(kotlin("stdlib"))
    compileOnly("com.google.code.gson:gson:2.13.2")

    testImplementation(kotlin("test-junit5"))
    testImplementation("com.google.code.gson:gson:2.13.2")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
}
