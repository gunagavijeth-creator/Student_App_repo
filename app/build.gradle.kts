import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

val local = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}
fun setting(name: String) = (providers.environmentVariable(name).orNull ?: local.getProperty(name, "")).trim()
val endpoint = setting("SUPABASE_URL").trimEnd('/')
val publishable = setting("SUPABASE_PUBLISHABLE_KEY")
require(endpoint.isEmpty() || endpoint.matches(Regex("https://[A-Za-z0-9.-]+")))
require(publishable.isEmpty() || publishable.matches(Regex("sb_publishable_[A-Za-z0-9_-]+"))) {
    "Only a Supabase publishable key may be included in this app."
}
val demoOnly = providers.gradleProperty("portableDemo").orNull == "true"
val schoolPreview = providers.gradleProperty("schoolPreview").orNull == "true"
require(!(schoolPreview && demoOnly)) { "Choose either schoolPreview or portableDemo." }
val portable = demoOnly || schoolPreview

android {
    namespace = "org.steadyschool.present"
    compileSdk = 37
    defaultConfig {
        applicationId = "org.steadyschool.present"
        minSdk = 26
        targetSdk = 37
        versionCode = 2
        versionName = "1.0.1"
        buildConfigField("String", "URL", "\"" + (if (demoOnly) "" else endpoint) + "\"")
        buildConfigField("String", "KEY", "\"" + (if (demoOnly) "" else publishable) + "\"")
    }
    if (portable) {
        defaultConfig.applicationIdSuffix = if (schoolPreview) ".preview" else ".demo"
    }
    sourceSets["main"].kotlin.directories.add(if (portable) "src/portable/java" else "src/connected/java")
    buildFeatures {
        compose = true
        buildConfig = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
val verifyReleaseSettings = tasks.register("verifyReleaseSettings") {
    doLast {
        check(!portable && endpoint.isNotBlank() && publishable.isNotBlank()) {
            "Release requires SUPABASE_URL and SUPABASE_PUBLISHABLE_KEY."
        }
    }
}
tasks.matching { it.name == "preReleaseBuild" }.configureEach { dependsOn(verifyReleaseSettings) }

dependencies {
    implementation("androidx.core:core-ktx:1.19.1")
    implementation(platform("androidx.compose:compose-bom:2026.02.01"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.11.0")
    implementation("androidx.datastore:datastore-preferences:1.1.7")
    if (!portable) {
        implementation("androidx.navigation:navigation-compose:2.9.8")
        implementation("androidx.work:work-runtime-ktx:2.11.2")
        implementation("com.patrykandpatrick.vico:compose-m3:2.3.6")
    }
    testImplementation("junit:junit:4.13.2")
}

