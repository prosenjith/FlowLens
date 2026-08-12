# Releasing FlowLens

This runbook records the manual process used for `0.1.0-alpha01` and the automated process used for
later releases. Publishing and Git tagging are external state changes and must be performed
intentionally by a maintainer after local and CI verification.

## Automated delivery

`.github/workflows/cd.yml` publishes tags matching `v*`. The workflow:

1. requires the tag to exactly match `v<flowlensVersion>` from `gradle.properties`
2. runs the complete build, JVM tests, Android sample assembly, and lint checks
3. creates and verifies the signed Maven Central bundle
4. uploads it to Central with automatic publication and waits for `PUBLISHED`
5. creates the GitHub release only after Central publication succeeds

Configure these secrets in the protected `maven-central` GitHub environment:

- `MAVEN_SIGNING_KEY`: ASCII-armored private signing key
- `MAVEN_SIGNING_PASSWORD`: signing-key passphrase
- `MAVEN_CENTRAL_USERNAME`: Central Portal token username
- `MAVEN_CENTRAL_PASSWORD`: Central Portal token password

The environment may require maintainer approval to protect the irreversible publication step. CD
does not run from branches or pull requests.

For a new release, update `flowlensVersion`, merge and verify CI, then create and push an annotated
matching tag. For example:

```text
git tag -a v0.1.0-alpha02 -m "FlowLens 0.1.0-alpha02"
git push origin v0.1.0-alpha02
```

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
repository-layout bundle. CD uploads that bundle through the official Portal API, avoiding a
third-party publishing plugin.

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
