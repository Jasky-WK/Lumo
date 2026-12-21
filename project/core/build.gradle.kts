plugins {
    kotlin("jvm")
}

// 纯 JVM 模块：不依赖 Android / Compose / Room，可被任何 Kotlin/JVM 项目复用。
// 包名沿用 app 侧 com.qingjizhang.app.util，使现有 import 无需改动。
java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}
