// Top-level build file where you can add configuration options common to all sub-projects/modules.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.jetbrains.kotlin.jvm) apply false
}

allprojects {
    group = "io.github.prosenjith"
    version = providers.gradleProperty("flowlensVersion").getOrElse("0.1.0-alpha01")
}

val cleanCentralStaging by tasks.registering(Delete::class) {
    delete(layout.buildDirectory.dir("central-staging"))
}

tasks.register<Zip>("centralBundle") {
    group = "publishing"
    description = "Builds the signed Maven Central Portal upload bundle."

    dependsOn(
        ":flowlens-core:publishMavenPublicationToCentralStagingRepository",
        ":flowlens-runtime:publishMavenPublicationToCentralStagingRepository",
    )
    from(layout.buildDirectory.dir("central-staging"))
    exclude(
        "**/maven-metadata.xml*",
        "**/*.asc.md5",
        "**/*.asc.sha1",
        "**/*.asc.sha256",
        "**/*.asc.sha512",
    )
    archiveFileName = "flowlens-${project.version}-central-bundle.zip"
    destinationDirectory = layout.buildDirectory.dir("distributions")
    inputs.property(
        "flowlensRelease",
        providers.gradleProperty("flowlensRelease").orElse("false"),
    )

    doFirst("require release mode") {
        check(inputs.properties["flowlensRelease"] == "true") {
            "centralBundle requires -PflowlensRelease=true and in-memory signing credentials."
        }
    }
}
