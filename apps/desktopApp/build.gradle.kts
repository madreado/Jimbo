import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.compose)
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    implementation(project(":ui:shared-ui"))
    implementation(project(":ui:designsystem"))
    implementation(project(":core:domain"))
    implementation(project(":core:data"))
    implementation(project(":core:protocols"))
    implementation(project(":core:oscar-core"))
    implementation(project(":core:platform"))
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.coroutines.swing)
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
}

compose.desktop {
    application {
        mainClass = "dev.jimmnext.desktop.DesktopMainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Dmg, TargetFormat.Deb)
            packageName = "Jimbo"
            packageVersion = "1.7.1"
            description = "Jimbo — multiplatform OSCAR / ICQ client"
            vendor = "Jimbo"
            windows {
                iconFile.set(project.file("icons/jimbo.ico"))
                menu = true
                menuGroup = "Jimbo"
                shortcut = true
                dirChooser = true
                perUserInstall = true
                upgradeUuid = "b4e8f7c2-9d3a-4c11-8a6e-5f2b7d1c90a4"
            }
        }
    }
}
