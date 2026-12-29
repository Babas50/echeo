buildscript {
    dependencies {
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.4.21")
    }
}

plugins {
    id("com.android.application") version "9.5.3" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.21" apply false
}

// Permet de placer les fichiers compilés hors du projet (chemins Windows accentués).
providers.gradleProperty("echeo.buildDir").orNull?.let { base ->
    allprojects { layout.buildDirectory.set(file("$base/${project.name}")) }
}
