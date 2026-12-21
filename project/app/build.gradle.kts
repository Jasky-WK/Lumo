import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
    // S4：消费 benchmark 模块生成的 Baseline Profile（跑过基准后自动生效）
    id("androidx.baselineprofile")
}

// N60：导出 Room schema（JSON），迁移测试（MigrationTestHelper）靠它创建旧版本库
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

// 签名文件不入库（见仓库根目录 .gitignore）：本地有 app/bookkeeping.jks 就用它签 Release；
// 别人 clone 下来没有这个文件时退回 debug 签名，保证 assembleRelease 依然能直接跑通。
// 密码同样不入库：优先读 app/keystore.properties（本地自建），其次环境变量，都没有就退回 debug 签名。
// keystore.properties 格式（本地创建，勿提交）：
//   storeFile=bookkeeping.jks
//   storePassword=你的密码
//   keyAlias=你的别名
//   keyPassword=你的密码
val releaseKeystore = file("bookkeeping.jks")
val keystorePropsFile = file("keystore.properties")
val keystoreProps = Properties().apply {
    if (keystorePropsFile.exists()) keystorePropsFile.inputStream().use { load(it) }
}
val storePass: String? = keystoreProps.getProperty("storePassword")
    ?: System.getenv("KEYSTORE_PASSWORD")
val keyPass: String? = keystoreProps.getProperty("keyPassword")
    ?: System.getenv("KEYSTORE_PASSWORD")
val keyAliasName: String? = keystoreProps.getProperty("keyAlias")
    ?: System.getenv("KEYSTORE_ALIAS")
val hasReleaseKeystore = releaseKeystore.exists() &&
    storePass != null && keyPass != null && keyAliasName != null

android {
    namespace = "com.qingjizhang.app"
    // 2.16.4 升底座：compileSdk 34 → 36（Compose 1.11 / Room 2.8 要求）；
    // targetSdk 保持 34 不动，避免 Android 15/16 的边缘到边缘行为改变影响现有布局。
    compileSdk = 37

    defaultConfig {
        applicationId = "com.qingjizhang.app"
        minSdk = 26
        targetSdk = 34
        versionCode = 230
        versionName = "3.1.0-beta8"
        vectorDrawables.useSupportLibrary = true
    }

    signingConfigs {
        if (hasReleaseKeystore) {
            create("release") {
                storeFile = releaseKeystore
                storePassword = storePass!!
                keyAlias = keyAliasName!!
                keyPassword = keyPass!!
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
        }
        release {
            // R8：代码压缩（摇树 + 优化）与资源压缩全开。
            // Release 包是体积与流畅度的唯一评估口径（Debug 包未优化，天然卡顿）。
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = if (hasReleaseKeystore) signingConfigs.getByName("release")
            else signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}")
    }

    testOptions {
        // N60：迁移测试跑在 Robolectric 上，需要能访问资源与 instrumentation
        unitTests.isIncludeAndroidResources = true
    }
}

// Kotlin 2.3 起 android.kotlinOptions 已废弃且被当作错误处理，统一改用 compilerOptions DSL
kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    // P1：纯 JVM 账务规则（金额 / 日期 / 口径），包名沿用 com.qingjizhang.app.util 故现有 import 不变
    implementation(project(":core"))

    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.core:core-splashscreen:1.0.1")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.4")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")

    // 2.16.4：Compose BOM 2024.09.03（1.7.x）→ 2026.04.01（Compose 1.11.0 / Material3 1.4）
    // 这是接 Backdrop（液态玻璃真折射）的前置条件，见 文档/规划/v2.16.4-升底座说明.md
    // 注意：不要再往上选 2026.09.00（Compose 1.12），那版强制 AGP 9.1+ 与 compileSdk 37
    val composeBom = platform("androidx.compose:compose-bom:2026.04.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    implementation("androidx.navigation:navigation-compose:2.9.5")

    implementation("androidx.room:room-runtime:2.8.5")
    implementation("androidx.room:room-ktx:2.8.5")
    ksp("androidx.room:room-compiler:2.8.5")
    // room-testing 2.8.5 + sqlite 2.6.x 有坑：旧版 createDatabase(name, version) 内部把绝对路径
    // 塞给 SupportSQLiteDriver，而 2.6.x 做的是「全路径严格相等」校验 → 迁移测试必抛 IllegalArgumentException。
    // 2.7.1 改成比较文件名（substringAfterLast），问题消失。
    implementation("androidx.sqlite:sqlite-framework:2.7.1")

    debugImplementation("androidx.compose.ui:ui-tooling")

    // S4：安装/消费 Baseline Profile（APK 内 profile 由 profileinstaller 在安装后编译）
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")
    baselineProfile(project(":benchmark"))

    // v2.17.0：G2 连续圆角（苹果 squircle）。只提供 Shape 与 Path，不含任何组件。
    // Apache-2.0。要求 Compose 1.10.1 / Kotlin 2.3.0，当前底座满足。
    implementation("io.github.kyant0:capsule:2.1.3")

    // v2.17.1：液态玻璃的**真折射**（AGSL 着色器：lens / 色散 / 模糊）。
    // 2.0.0 是「Compose 1.11.0 + Kotlin 2.3.21」这一档，正好对上我们的 1.11.0 / 2.3.20；
    // 2.0.1 要求 Compose 1.12 + Kotlin 2.4.10（会强制 AGP 9.1），不能再往上。
    // ⚠️ 它的 AAR 声明 minCompileSdk=37，所以 compileSdk 必须 ≥ 37。
    // 这是替代 haze 的：haze 只能模糊，不会把背景「挤」进玻璃边缘。
    implementation("io.github.kyant0:backdrop:2.0.0")

    testImplementation("junit:junit:4.13.2")
    // N60：Room 迁移测试（Robolectric 提供 Android 运行时，首次运行会下载 android-all）
    // 4.12.1 只认到 SDK 34，compileSdk 升 36 后必须同步抬
    testImplementation("org.robolectric:robolectric:4.17")
    testImplementation("androidx.test:core:1.7.0")
    testImplementation("androidx.room:room-testing:2.8.5")
}
