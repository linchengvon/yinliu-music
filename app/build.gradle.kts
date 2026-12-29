import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
    id("com.google.dagger.hilt.android")
}

// 发布私钥与口令从工程外（-PyinliuSigningProperties=...）或本地被忽略的文件读取；
// 缺失时 release 任务仍可编译为未签名包。
val releaseSigningFile = rootProject.file(
    providers.gradleProperty("yinliuSigningProperties").orNull ?: "keystore.properties"
)
val releaseSigning = Properties().apply {
    if (releaseSigningFile.isFile) releaseSigningFile.inputStream().use { load(it) }
}

android {
    namespace = "com.yinliu.music"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.yinliu.music"
        minSdk = 26
        targetSdk = 35
        versionCode = 12
        versionName = "1.6.2"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    flavorDimensions += "distribution"
    productFlavors {
        create("public") {
            dimension = "distribution"
            applicationIdSuffix = ".public"
            versionNameSuffix = "-public"
        }
    }

    signingConfigs {
        if (releaseSigningFile.isFile) {
            create("release") {
                storeFile = releaseSigningFile.parentFile.resolve(releaseSigning.getProperty("storeFile"))
                storePassword = releaseSigning.getProperty("storePassword")
                keyAlias = releaseSigning.getProperty("keyAlias")
                keyPassword = releaseSigning.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("release")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true; buildConfig = true }
    packaging {
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}", "META-INF/DEPENDENCIES", "META-INF/LICENSE*")
    }
    lint {
        // JVM unit tests are executed by Gradle. AGP 8.7's bundled Kotlin FIR analyzer
        // crashes on the existing QueueLogicTest, so lint production sources only.
        checkTestSources = false
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    androidTestImplementation(composeBom)
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.hilt:hilt-navigation-compose:1.2.0")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.media3:media3-exoplayer:1.5.1")
    implementation("androidx.media3:media3-session:1.5.1")
    implementation("androidx.media3:media3-common:1.5.1")
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")
    implementation("com.google.dagger:hilt-android:2.52")
    ksp("com.google.dagger:hilt-compiler:2.52")
    implementation("androidx.documentfile:documentfile:1.0.1")
    implementation("androidx.palette:palette-ktx:1.0.0")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("com.mpatric:mp3agic:0.9.1")
    implementation(project(":extension-api"))

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
}

// Media3 通过 Guava 的 ListenableFuture 暴露异步结果。锁定已修复可被原生反序列化触发的
// GHSA-xxph-c9ww-hj94 的版本；即使当前应用不接触 ObjectInputStream，也不保留已知高危传递依赖。
configurations.configureEach {
    resolutionStrategy.force("com.google.guava:guava:33.7.2-android")
}

ksp { arg("room.schemaLocation", "$projectDir/schemas") }

val distVersion = "1.6.2"
val distDirectory = rootProject.layout.projectDirectory.dir("dist")

tasks.register<Copy>("distPublicRelease") {
    group = "release"
    description = "Builds the signed public release and exports the distributably named APK."
    dependsOn("assemblePublicRelease")
    inputs.property("distVersion", distVersion)
    from(layout.buildDirectory.file("outputs/apk/public/release/app-public-release.apk"))
    into(distDirectory)
    rename { "xinle-public-$distVersion.apk" }
}
