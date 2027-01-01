---
title: Publishing a release
---
# Publishing a release

Safe Emit ships as three things:

| What | Where | Coordinates |
|---|---|---|
| Compiler plugin | Maven Central | `io.github.rajumark.kazoo:safe-emit` |
| Gradle plugin | Gradle Plugin Portal and Maven Central | id `io.github.rajumark.kazoo.safe-emit`, artifact `io.github.rajumark.kazoo:safe-emit-gradle-plugin` |
| Plugin marker | Maven Central | `io.github.rajumark.kazoo.safe-emit:io.github.rajumark.kazoo.safe-emit.gradle.plugin` |

Releases run from GitHub Actions (`.github/workflows/release.yml`). The workflow reads every credential from
repository secrets, so no password, token or key is ever stored in this repository.

## One-time setup

Only the project owner can do these steps, on their own accounts and their own computer.

### 1. Maven Central namespace

Sign in at [central.sonatype.com](https://central.sonatype.com) and open **Namespaces**. `io.github.rajumark`
should show as verified. It also covers `io.github.rajumark.kazoo`, so nothing new is needed.

### 2. Central Portal user token

In the Central Portal, open the user token page from your account menu (central.sonatype.com/usertoken) and
generate a token. It gives a username and a password. Those two values become the `MAVEN_CENTRAL_USERNAME` and
`MAVEN_CENTRAL_PASSWORD` secrets. If a token was ever pasted anywhere else, revoke it there and make a new one.

### 3. GPG signing key

Maven Central needs every file signed. An existing key works. To make a new one:

```bash
gpg --full-generate-key            # RSA, 4096 bits, with a passphrase
gpg --list-secret-keys --keyid-format=long
```

Publish the public key so Maven Central can check the signatures:

```bash
gpg --keyserver keyserver.ubuntu.com --send-keys <KEY_ID>
gpg --keyserver keys.openpgp.org --send-keys <KEY_ID>
```

The private key, exported as an ASCII-armored block, becomes `SIGNING_KEY`, and its passphrase becomes
`SIGNING_KEY_PASSWORD`.

### 4. Gradle Plugin Portal API key

Sign in at [plugins.gradle.org](https://plugins.gradle.org) **with the GitHub account `rajumark`**. The portal only
accepts `io.github.rajumark.*` plugin ids from the account linked to that GitHub user. Open your profile, then
**API Keys**. The key and secret become `GRADLE_PUBLISH_KEY` and `GRADLE_PUBLISH_SECRET`.

### 5. Add the repository secrets

In the repository, open **Settings > Secrets and variables > Actions > New repository secret** and add:

| Secret | Value |
|---|---|
| `MAVEN_CENTRAL_USERNAME` | User token username (step 2) |
| `MAVEN_CENTRAL_PASSWORD` | User token password (step 2) |
| `SIGNING_KEY` | Whole ASCII-armored private key, `-----BEGIN PGP PRIVATE KEY BLOCK-----` through `-----END ...-----` |
| `SIGNING_KEY_PASSWORD` | The key's passphrase |
| `GRADLE_PUBLISH_KEY` | Plugin Portal API key (step 4) |
| `GRADLE_PUBLISH_SECRET` | Plugin Portal API secret (step 4) |

With the GitHub CLI you can add them without copying anything through the clipboard. Each command prompts for the
value, or reads it from a pipe:

```bash
gh secret set MAVEN_CENTRAL_USERNAME -R rajumark/safe-emit
gh secret set MAVEN_CENTRAL_PASSWORD -R rajumark/safe-emit
gpg --armor --export-secret-keys <KEY_ID> | gh secret set SIGNING_KEY -R rajumark/safe-emit
gh secret set SIGNING_KEY_PASSWORD -R rajumark/safe-emit
gh secret set GRADLE_PUBLISH_KEY -R rajumark/safe-emit
gh secret set GRADLE_PUBLISH_SECRET -R rajumark/safe-emit
```

## Releasing a version

1. Set the version in `gradle.properties` (`safeEmitVersion=0.1.0`) and push that commit.
2. Tag it and push the tag:

   ```bash
   git tag v0.1.0
   git push origin v0.1.0
   ```

The workflow checks that the tag matches `safeEmitVersion`, runs the tests, uploads both Maven artifacts to Maven
Central and releases them, then publishes the Gradle plugin to the Plugin Portal.

### First release: review before it goes public

A Maven Central release can't be deleted. For the first one you may prefer to look at it before it goes out:

1. In **Actions > Release > Run workflow**, leave **Release on Maven Central automatically** unticked and untick
   **Also publish to the Gradle Plugin Portal**.
2. When the run finishes, open **Deployments** in the Central Portal, check the files, and press **Publish**.
3. Run the workflow once more with only the Plugin Portal box ticked, or publish that part from your computer with
   `./gradlew :safe-emit-gradle-plugin:publishPlugins`.

### What happens next

- Maven Central usually serves new files within about 30 minutes. Search on central.sonatype.com can take longer.
- The first version of a new plugin on the Gradle Plugin Portal is reviewed by hand, and the portal emails you when
  it's accepted. Later versions usually go live straight away.
- Once both are live, the "isn't on Maven Central yet" note in Getting started and the README can go.

## Checking a build locally

Publishing to your local Maven repository needs no keys and no accounts:

```bash
./gradlew :safe-emit-compiler-plugin:publishToMavenLocal :safe-emit-gradle-plugin:publishToMavenLocal
cd samples/consumer && ../../gradlew compileKotlin    # resolves the plugin from mavenLocal; fails on the two sample bugs
```

Projects that use the Gradle plugin need `mavenCentral()` in their repositories, because the plugin adds the
compiler plugin artifact from there.
