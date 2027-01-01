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

Only the project owner can do these steps, on their own accounts. Everything works from a phone's browser; no
computer is needed.

### 1. Maven Central namespace

Sign in at [central.sonatype.com](https://central.sonatype.com) and open **Namespaces**. `io.github.rajumark`
should show as verified. It also covers `io.github.rajumark.kazoo`, so nothing new is needed.

### 2. Central Portal user token

In the Central Portal, open the user token page from your account menu (central.sonatype.com/usertoken) and
generate a token. It gives a username and a password. If a token was ever pasted anywhere else, revoke it and
make a new one.

### 3. Add the repository secrets

Open **github.com/rajumark/safe-emit/settings/secrets/actions** (on a phone, the browser's "Desktop site" option
shows the full settings page), tap **New repository secret**, and type each value straight into GitHub:

| Secret | Value | Needed |
|---|---|---|
| `MAVEN_CENTRAL_USERNAME` | User token username (step 2) | Yes |
| `MAVEN_CENTRAL_PASSWORD` | User token password (step 2) | Yes |
| `GRADLE_PUBLISH_KEY` | Plugin Portal API key (step 5) | For the Plugin Portal |
| `GRADLE_PUBLISH_SECRET` | Plugin Portal API secret (step 5) | For the Plugin Portal |
| `SIGNING_KEY`, `SIGNING_KEY_PASSWORD` | Your own ASCII-armored GPG private key and its passphrase | No (see step 4) |

### 4. Signing

Maven Central needs every file signed with a GPG key whose public half is on a keyserver it checks
(keyserver.ubuntu.com, keys.openpgp.org or pgp.mit.edu).

- **Without a signing secret (default):** each release run creates a one-time key, uploads its public half to
  keyserver.ubuntu.com and keys.openpgp.org, waits until the keyserver serves it, and signs with it. The private
  half only exists inside that run and is deleted when it ends. The fingerprint is shown in the run's summary.
- **With `SIGNING_KEY` set:** your own key signs instead. Every release is then signed by the same key, which people
  who verify signatures can recognise across versions. You can switch to this later from a computer.

The one-time key is a trade-off: Maven Central accepts it, but each release carries a different key with no link
to your identity, so a signature shows the files weren't changed after the release, not who made them.

### 5. Gradle Plugin Portal API key (can come later)

Sign in at [plugins.gradle.org](https://plugins.gradle.org) **with the GitHub account `rajumark`** (use "Login with
GitHub"). The portal only accepts `io.github.rajumark.*` plugin ids from the account linked to that GitHub user.
Open your profile, then **API Keys**, and add the key and secret as `GRADLE_PUBLISH_KEY` and
`GRADLE_PUBLISH_SECRET`. Until both are set, the release skips the Plugin Portal and publishes only to Maven
Central; the Gradle plugin is still usable from Maven Central with `mavenCentral()` in `pluginManagement`.

To put a version that is already on Maven Central onto the Plugin Portal afterwards, open **Actions > Release >
Run workflow**, untick **Publish to Maven Central**, keep **Also publish to the Gradle Plugin Portal** ticked, and
run it from `main`. Do this before `main` changes the Gradle plugin or `safeEmitVersion`, so the Plugin Portal gets
the same code that was released.

## Releasing a version

The version comes from `gradle.properties` (`safeEmitVersion=0.1.0`). On github.com (works on a phone):

1. Open **github.com/rajumark/safe-emit/releases/new**.
2. Under **Choose a tag**, type `v0.1.0` and pick **Create new tag: v0.1.0 on publish**. Target: `main`.
3. Give it a title such as `Safe Emit 0.1.0` and tap **Publish release**.

Creating the tag starts the **Release** workflow. It checks that the tag matches `safeEmitVersion`, runs the
tests, signs and uploads both Maven artifacts to Maven Central and releases them, then publishes the Gradle plugin
to the Plugin Portal if its secrets are set. Follow it under the **Actions** tab.

From a computer the same thing is `git tag v0.1.0 && git push origin v0.1.0`.

### First release: review before it goes public

A Maven Central release can't be deleted. For the first one you may prefer to look at it before it goes out:

1. In **Actions > Release > Run workflow**, leave **Release on Maven Central automatically** unticked.
2. When the run finishes, open **Deployments** in the Central Portal, check the files, and press **Publish**.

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
