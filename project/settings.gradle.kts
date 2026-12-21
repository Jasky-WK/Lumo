pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "Bookkeeping"
// P1：纯 JVM 账务规则模块（Money / DateFmt / LedgerRules），无 Android 依赖，可独立发布
include(":core")
include(":app")
// S4：性能基准 / Baseline Profile 生成模块（不参与 App 打包，只在跑基准时用到）
include(":benchmark")
