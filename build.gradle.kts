plugins {
    // 仅声明插件版本，不直接应用
    id("com.android.application") version "8.2.0" apply false
    id("org.jetbrains.kotlin.android") version "1.9.10" apply false
}

// ✅ 可选：统一构建脚本仓库配置（冗余但安全）
buildscript {
    repositories {
        google()
        mavenCentral()
    }
    dependencies {
        classpath("com.android.tools.build:gradle:8.2.0")
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:1.9.10")
    }
}

// ✅ 定义全局 clean 任务
tasks.register<Delete>("clean") {
    delete(rootProject.buildDir)
}
