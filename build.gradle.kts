buildscript {
    // AGP compiles Kotlin itself; this raises the Kotlin version it uses.
    dependencies { classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.4.21") }
}
plugins {
    id("com.android.application") version "9.5.3" apply false
}
