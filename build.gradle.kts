plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
    application
}

group = "beadio"
version = "0.0.1"

application {
    mainClass.set("io.ktor.server.netty.EngineMain")

    applicationDefaultJvmArgs = listOf("-Dio.ktor.development=false")
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    // BOM
    implementation(platform(libs.ktor.bom))
    implementation(platform(libs.coroutines.bom))
    implementation(platform(libs.koin.bom))

    // Ktor Server
    implementation(libs.bundles.ktor.server)
    implementation(libs.bundles.ktor.serialization)
    implementation(libs.ktor.server.status.pages)

    // Coroutines
    implementation(libs.coroutines.core)

    // Serialization
    implementation(libs.serialization.json)

    // Playwright
    implementation(libs.playwright)

    // Koin DI
    implementation(libs.bundles.koin)

    // Logging
    implementation(libs.bundles.logging)

    // Test
    testImplementation(libs.ktor.server.test)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.coroutines.test)
    testImplementation(libs.koin.test)
}