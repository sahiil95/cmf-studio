plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.cmfwatch.companion"
    compileSdk = 36

    defaultConfig {
        minSdk = 31
        consumerProguardFiles("consumer-rules.pro")
        buildConfigField("int", "CI_BUILD_NUMBER", "0")
        buildConfigField("String", "GITHUB_REPO", "\"sahiil95/cmf-studio\"")
        buildConfigField("String", "VERSION_NAME", "\"0.3.0\"")
        buildConfigField("int", "VERSION_CODE", "3")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(libs.core.ktx)
    implementation(libs.lifecycle.runtime.ktx)
    implementation(libs.activity.compose)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.icons.extended)

    implementation(libs.coroutines.android)
    implementation(libs.lifecycle.viewmodel.compose)

    implementation(libs.play.services.code.scanner)
    implementation(libs.play.services.auth)
    implementation(libs.health.connect)
    implementation(libs.fragment.ktx)

    testImplementation(libs.junit)
}
