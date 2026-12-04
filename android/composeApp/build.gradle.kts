import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
	alias(libs.plugins.kotlin.multiplatform)
	alias(libs.plugins.android.kmp.library)
	alias(libs.plugins.compose.multiplatform)
	alias(libs.plugins.compose.compiler)
}

kotlin {
	androidLibrary {
		namespace = "su.xash.engine.shared"
		compileSdk = 35
		minSdk = 21

		androidResources {
			enable = true
		}

		compilerOptions {
			jvmTarget.set(JvmTarget.JVM_11)
		}
	}

	jvm("desktop") {
		compilerOptions {
			jvmTarget.set(JvmTarget.JVM_11)
		}
	}

	listOf(
		iosX64(),
		iosArm64(),
		iosSimulatorArm64()
	).forEach { iosTarget ->
		iosTarget.binaries.framework {
			baseName = "ComposeApp"
			isStatic = true
		}
	}

	sourceSets {
		commonMain.dependencies {
			implementation(compose.runtime)
			implementation(compose.foundation)
			implementation(compose.material3)
			implementation(compose.ui)
			implementation(compose.components.resources)
			implementation(compose.materialIconsExtended)
			implementation(libs.kotlinx.coroutines.core)
			implementation(libs.lifecycle.viewmodel.compose)
			implementation(libs.navigation.compose)
		}

		val desktopMain by getting {
			dependencies {
				implementation(compose.desktop.currentOs)
				implementation(libs.kotlinx.coroutines.swing)
			}
		}
	}
}

compose.resources {
	packageOfResClass = "su.xash.engine.shared.resources"
}
