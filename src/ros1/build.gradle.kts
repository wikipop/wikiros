plugins {
    id("org.jetbrains.kotlin.jvm")
}

kotlin {
    jvmToolchain(25)
}

dependencies {
    implementation(project(":core"))
    compileOnly(kotlin("stdlib"))

    testImplementation(kotlin("test-junit5"))
    testRuntimeOnly("com.google.code.gson:gson:2.13.2")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
}
