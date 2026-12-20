import org.gradle.testing.jacoco.tasks.JacocoReport

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    jacoco
}

android {
    namespace = "com.timegate.app"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.timegate.app"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            // V1 暂不开混淆/压缩，保持 Debug 与 Release 行为一致，方便审计。
            // S14 发布工程时再决定是否开启 minify + 签名配置。
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        // 内置 Kotlin（AGP 9）会自动把 Kotlin jvmTarget 对齐到 targetCompatibility（17），
        // 无需额外 kotlin { compilerOptions { jvmTarget } }。
    }

    buildFeatures {
        compose = true
    }
}

// Room schema JSON 导出目录（app/schemas，OWNERSHIP 归 S06，勿手改）
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.animation)
    debugImplementation(libs.androidx.compose.ui.tooling)

    // Room（S06 数据层，走 KSP，不用 kapt）
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    testImplementation(libs.junit)

    // AndroidX Test（S12 仪器测试；Compose 测试由 BOM 管版本）
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.core.ktx)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}

// 核心逻辑覆盖率报告（S12 CR-8，G2 门禁用）
tasks.register<JacocoReport>("jacocoCoreReport") {
    dependsOn("testDebugUnitTest")
    executionData.setFrom(fileTree(layout.buildDirectory.dir("jacoco")) { include("*.exec") })
    sourceDirectories.setFrom(files("src/main/java"))
    classDirectories.setFrom(
        fileTree(layout.buildDirectory) {
            include("intermediates/built_in_kotlinc/debug/compileDebugKotlin/classes/**")  // AGP 9 内置 Kotlin
            include("tmp/kotlin-classes/debug/**")                                          // AGP 8 兼容
            exclude("**/R.class", "**/R\$*.class", "**/BuildConfig.*")
        },
    )
    reports {
        xml.required = true
        xml.outputLocation = layout.buildDirectory.file("reports/jacoco/core/jacoco.xml")
        html.required = true
        html.outputLocation = layout.buildDirectory.dir("reports/jacoco/core")
    }
}
