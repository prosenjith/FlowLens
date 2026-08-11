plugins {
    application
    alias(libs.plugins.jetbrains.kotlin.jvm)
}

java {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
}

kotlin {
    compilerOptions {
        jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11
    }
}

dependencies {
    implementation(project(":flowlens-runtime"))
    implementation(libs.kotlinx.coroutines.core)
}

application {
    mainClass = "dev.flowlens.benchmark.TraceOverheadBenchmarkKt"
}
