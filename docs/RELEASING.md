# Releasing FlowLens

This runbook records the process used for `0.1.0-alpha01` and applies to later alpha releases.
Publishing and Git tagging are external state changes and must be performed intentionally by a
maintainer after local and CI verification.

## Alpha scope

The public artifacts are:

- `io.github.prosenjith:flowlens-core:0.1.0-alpha01`
- `io.github.prosenjith:flowlens-runtime:0.1.0-alpha01`

The Android sample and benchmark harness are not published. The API remains experimental, and this
release makes no binary-compatibility commitment.

## Before publishing

1. Confirm the version in `gradle.properties` is the intended release version.
2. Confirm `git status --short` is empty.
3. Run:

   ```text
   ./gradlew clean build :samples:android-app:assembleDebug \
     :flowlens-core:generatePomFileForMavenPublication \
     :flowlens-runtime:generatePomFileForMavenPublication
   ```

4. Inspect the generated POM files under each library module's
   `build/publications/maven/` directory.
5. Push the candidate commit and require a successful CI run.
6. Confirm the README still describes the artifact's actual availability.

## Publication environment

The target distribution is Maven Central under the `io.github.prosenjith` namespace. Sign in to the
Central Publisher Portal with the matching GitHub account and confirm the namespace is verified.

Sonatype does not currently provide an official Gradle plugin for the Central Publisher Portal.
The build therefore uses Gradle's built-in Maven Publish and Signing plugins to produce a signed
repository-layout bundle for manual Portal upload. This avoids adding a third-party publishing
plugin to the project.

Export the ASCII-armored private key and its password through Gradle project properties. In CI,
the conventional environment-variable form keeps them out of command history and version control:

```text
ORG_GRADLE_PROJECT_signingKey=<ASCII-armored-private-key>
ORG_GRADLE_PROJECT_signingPassword=<key-password>
```

Then create the upload bundle:

```text
./gradlew centralBundle -PflowlensRelease=true
```

`flowlensRelease=true` makes signing mandatory, so the task fails instead of creating a release
bundle when either signing property is missing. Never upload a bundle built without that flag.

The output is `build/distributions/flowlens-0.1.0-alpha01-central-bundle.zip`. Inspect its contents,
then upload it as a user-managed deployment in the Central Publisher Portal. Do not enable
automatic publication for the first alpha: validation should complete before a maintainer chooses
the Portal's publish action.

## Publish and tag

After Maven Central has accepted both artifacts:

1. Test the documented dependency from a separate consumer project.
2. Update the README to name the public repository and remove the unpublished warning.
3. Create an annotated `v0.1.0-alpha01` tag from the verified commit.
4. Push the tag and create release notes that link the MVP outcome, benchmark evidence, known
   limitations, and API documentation.

## After release

The `0.1.0-alpha01` artifacts were published to Maven Central under deployment
`407d8019-1859-4063-85e0-1d6da2e8c71b`. Both POMs were confirmed on Maven Central, and an isolated
Gradle consumer compiled successfully against `flowlens-runtime` using only `mavenCentral()`.

Collect feedback about usefulness, API clarity, runtime overhead, and missing debugging context.
Use that evidence to choose between a `0.1.x` runtime refinement and the proposed `0.2.x` Android
developer viewer. Android-device performance measurement remains a pre-alpha follow-up and should
be completed before making stronger performance claims.
