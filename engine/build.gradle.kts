plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    jvmToolchain(libs.versions.jdk.get().toInt())
}

dependencies {
    api(libs.kotlinx.coroutines.core)
    api(libs.kotlinx.serialization.json)

    testImplementation(libs.junit)
    testImplementation(libs.kotlin.test.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.turbine)
}

tasks.test {
    // AppConfigParserTest compares its copy with the app asset, so a change there must rerun the tests.
    inputs.file(rootProject.file("app/src/main/assets/config/defaults.json"))
    // InsightCatalogParserTest reads the shipped catalog and checks its string keys.
    inputs.file(rootProject.file("app/src/main/assets/catalog/insights.json"))
    inputs.file(rootProject.file("app/src/main/res/values/strings.xml"))
}
