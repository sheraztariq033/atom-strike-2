# AGENTS.md

Instructions for contributors and coding agents working in the **Atom Strike** Android repository.

## Project Structure

- Single-module Android application (`:app`) configured in `settings.gradle.kts` and `app/build.gradle.kts`.
- Uses JDK 21 and Gradle 9.3.1 (via `./gradlew`).

## Local Verification Commands

Run the same Gradle checks that GitHub Actions executes in `.github/workflows/build-apk.yml` before opening or updating a pull request:

### 1. Kotlin Formatting & Style Enforcement (Spotless)

This repository enforces official Kotlin code style (`ktlint_official` via `.editorconfig` and `gradle.properties`) using **Spotless** (`com.diffplug.spotless`) with `ktlint` across all `.kt` files under `app/src/` and all `.kts` Gradle scripts.

- **Check formatting (strict mode, matches CI):**
  ```bash
  ./gradlew spotlessCheck
  ```
- **Check formatting with CI flags (exact CI command):**
  ```bash
  ./gradlew spotlessCheck --stacktrace --no-daemon
  ```
- **Auto-format all Kotlin and Gradle Kotlin DSL files:**
  ```bash
  ./gradlew spotlessApply
  ```
- **Install Git pre-commit hooks (sets `core.hooksPath` to `.githooks`):**
  ```bash
  ./gradlew installGitHooks
  ```

### 2. Unit Tests

```bash
./gradlew :app:testDebugUnitTest --stacktrace --no-daemon
```

HTML test reports are written to `app/build/reports/tests/testDebugUnitTest/`.

### 3. Android Lint

```bash
./gradlew :app:lintDebug --stacktrace --no-daemon
```

Lint reports are written to `app/build/reports/lint-results-debug.html` and `app/build/reports/lint-results-debug.xml`.

### 4. Debug APK Assembly

```bash
./gradlew :app:assembleDebug --stacktrace --no-daemon
```

> **Note:** `:app:assembleDebug` expects a `debug.keystore` file at the repository root (which is gitignored). If it is not present locally, generate one matching CI:
>
> ```bash
> keytool -genkeypair -v -keystore debug.keystore -storepass android \
>   -alias androiddebugkey -keypass android -keyalg RSA -keysize 2048 \
>   -validity 10000 -dname "CN=Android Debug,O=Android,C=US"
> ```

If `gradle/wrapper/gradle-wrapper.jar` is unavailable in an environment, substitute `gradle` (version 9.3.1) in place of `./gradlew`.

## Git Hooks

A versioned pre-commit hook lives at `.githooks/pre-commit`. Once installed via `./gradlew installGitHooks`, every `git commit` automatically runs `./gradlew spotlessCheck` in strict mode and aborts the commit if any formatting violations exist.

## Guardrails

- Do **not** modify `signingConfigs`, `signingConfig` assignments, or `buildTypes` in `app/build.gradle.kts`.
- Keep `testOptions { unitTests { isIncludeAndroidResources = true } }` in `app/build.gradle.kts` so Robolectric tests can load Android resources.
- Keep `org.gradle.caching=true` and `org.gradle.configuration-cache=true` in `gradle.properties` working with Gradle 9.3.1.
- Keep `repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)` in `settings.gradle.kts`.
- Do not disable Android Lint checks or weaken test assertions to bypass CI failures.
- Always run `./gradlew spotlessApply` and `./gradlew spotlessCheck --stacktrace --no-daemon` before opening a pull request.
