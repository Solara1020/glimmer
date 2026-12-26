// 和现有可用组合保持一致（旧项目验证过 AGP 9.4.1 + Compose 插件 2.4.21 + Chaquopy 17.1.0 + Gradle 9.8.2）
plugins {
    id("com.android.application") version "9.4.1" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.21" apply false
    id("com.chaquo.python") version "17.1.0" apply false
}
