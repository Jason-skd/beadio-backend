plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ktor)
}

group = "com.github.jasonskd.beadio_backend"
version = "0.0.1"

application {
    mainClass.set("io.ktor.server.netty.EngineMain")
}

ktor {
    fatJar {
        archiveFileName.set("beadio-backend.jar")
    }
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