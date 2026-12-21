plugins {
    alias(libs.plugins.jvm)
    alias(libs.plugins.serialization)
}
kotlin { jvmToolchain(17) }
dependencies {
    implementation(libs.json)
    implementation(libs.coroutines)
    testImplementation(libs.junit)
}
