// Top-level build file where you can add configuration options common to all sub-projects/modules.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.google.devtools.ksp) apply false
    alias(libs.plugins.secrets) apply false
    alias(libs.plugins.google.services) apply false
    alias(libs.plugins.spotless)
}

spotless {
    kotlinGradle {
        target("*.kts")
        ktlint().setEditorConfigPath(rootProject.file(".editorconfig"))
    }
}

tasks.register<Exec>("installGitHooks") {
    group = "git hooks"
    description = "Configures Git to use .githooks and ensures pre-commit hook is executable."
    val preCommitHook = layout.projectDirectory.file(".githooks/pre-commit").asFile
    workingDir = layout.projectDirectory.asFile
    commandLine("git", "config", "core.hooksPath", ".githooks")
    doFirst {
        if (preCommitHook.exists()) {
            preCommitHook.setExecutable(true, false)
        }
    }
}
