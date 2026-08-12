plugins {
    id("java-library")
    id("maven-publish")
    id("signing")
    alias(libs.plugins.jetbrains.kotlin.jvm)
}
java {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
    withSourcesJar()
    withJavadocJar()
}
kotlin {
    compilerOptions {
        jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11
    }
}

dependencies {
    api(project(":flowlens-core"))
    api(libs.kotlinx.coroutines.core)

    testImplementation(libs.junit)
}

publishing {
    publications {
        create<MavenPublication>("maven") {
            from(components["java"])
            artifactId = "flowlens-runtime"

            pom {
                name = "FlowLens Runtime"
                description = "Development-time lifecycle tracing for Kotlin Flow."
                url = "https://github.com/prosenjith/FlowLens"
                inceptionYear = "2026"
                licenses {
                    license {
                        name = "The Apache License, Version 2.0"
                        url = "https://www.apache.org/licenses/LICENSE-2.0.txt"
                        distribution = "repo"
                    }
                }
                developers {
                    developer {
                        id = "prosenjith"
                        name = "Prosenjith Roy Shuvo"
                    }
                }
                scm {
                    connection = "scm:git:https://github.com/prosenjith/FlowLens.git"
                    developerConnection = "scm:git:ssh://git@github.com/prosenjith/FlowLens.git"
                    url = "https://github.com/prosenjith/FlowLens"
                }
            }
        }
    }
    repositories {
        maven {
            name = "centralStaging"
            url = rootProject.layout.buildDirectory.dir("central-staging").get().asFile.toURI()
        }
    }
}

tasks.withType<org.gradle.api.publish.maven.tasks.PublishToMavenRepository>().configureEach {
    if (repository.name == "centralStaging") {
        dependsOn(rootProject.tasks.named("cleanCentralStaging"))
    }
}

signing {
    val signingKey = providers.gradleProperty("signingKey").orNull
    val signingPassword = providers.gradleProperty("signingPassword").orNull
    if (signingKey != null) {
        useInMemoryPgpKeys(signingKey, signingPassword)
    }
    isRequired = providers.gradleProperty("flowlensRelease").orNull == "true"
    sign(publishing.publications["maven"])
}
