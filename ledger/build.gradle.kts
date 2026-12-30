plugins {
    alias(libs.plugins.jvm)
    alias(libs.plugins.serialization)
}
kotlin { jvmToolchain(17) }
dependencies {
    implementation(libs.serialization.core)
    testImplementation(libs.json)
    implementation(libs.coroutines)
    testImplementation(libs.junit)
}
