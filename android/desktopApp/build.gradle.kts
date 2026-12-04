import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
	alias(libs.plugins.kotlin.multiplatform)
	alias(libs.plugins.compose.multiplatform)
	alias(libs.plugins.compose.compiler)
}

kotlin {
	jvm {
		compilerOptions {
			jvmTarget.set(JvmTarget.JVM_11)
		}
	}

	sourceSets {
		jvmMain.dependencies {
			implementation(project(":composeApp"))
			implementation(compose.desktop.currentOs)
			implementation(libs.kotlinx.coroutines.swing)
		}
	}
}

compose.desktop {
	application {
		mainClass = "su.xash.engine.MainKt"
		jvmArgs(
			"-Xms16m",
			"-Xmx128m",
			"-XX:+UseSerialGC",
			"-XX:MinHeapFreeRatio=10",
			"-XX:MaxHeapFreeRatio=20",
		)

		nativeDistributions {
			targetFormats(
				TargetFormat.Dmg,
				TargetFormat.Msi,
				TargetFormat.Exe,
				TargetFormat.Deb,
				TargetFormat.AppImage
			)
			packageName = "Xash3D FWGS"
			packageVersion = "1.0.0"
			description = "Xash3D FWGS Launcher"
			vendor = "FWGS"
			appResourcesRootDir.set(project.layout.projectDirectory.dir("resources"))

			macOS {
				bundleID = "su.xash.engine"
				iconFile.set(project.file("icons/icon.icns"))
			}

			windows {
				menuGroup = "Xash3D FWGS"
				upgradeUuid = "9f1e2c3a-4b5d-4e6f-8a9b-0c1d2e3f4a5b"
				iconFile.set(project.file("icons/icon.ico"))
			}

			linux {
				packageName = "xash3d-fwgs"
				iconFile.set(project.file("icons/icon.png"))
			}
		}
	}
}
