import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.google.services) apply false
}

if (file("google-services.json").isFile) {
    apply(plugin = "com.google.gms.google-services")
}

val releaseSigningProps = Properties().apply {
    val externalProps = file("${System.getProperty("user.home")}/.keystores/exyt-release.properties")
    if (externalProps.isFile) {
        externalProps.inputStream().use(::load)
    }
}

fun signingValue(propKey: String, envKey: String): String? =
    (project.findProperty(envKey) as String?)?.takeIf { it.isNotBlank() }
        ?: System.getenv(envKey)?.takeIf { it.isNotBlank() }
        ?: releaseSigningProps.getProperty(propKey)?.takeIf { it.isNotBlank() }

val releaseStoreFilePath = signingValue("storeFile", "EXYT_STORE_FILE")
val releaseStorePassword = signingValue("storePassword", "EXYT_STORE_PASSWORD")
val releaseKeyAlias = signingValue("keyAlias", "EXYT_KEY_ALIAS")
val releaseKeyPassword = signingValue("keyPassword", "EXYT_KEY_PASSWORD")
val hasReleaseSigning = !releaseStoreFilePath.isNullOrBlank() &&
    file(releaseStoreFilePath).isFile &&
    !releaseStorePassword.isNullOrBlank() &&
    !releaseKeyAlias.isNullOrBlank() &&
    !releaseKeyPassword.isNullOrBlank()

android {
    namespace = "app.exitplan.mobile"
    compileSdk = 37

    defaultConfig {
        applicationId = "app.exitplan.mobile"
        minSdk = 26
        targetSdk = 37
        versionCode = 3
        versionName = "1.2.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        val debugApiUrl = (project.findProperty("apiBaseUrl") as String?) ?: "https://exyt-api.erayjs.workers.dev"
        buildConfigField("String", "API_BASE_URL", "\"$debugApiUrl\"")
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(releaseStoreFilePath!!)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
            val releaseApiUrl = (project.findProperty("releaseApiBaseUrl") as String?) ?: "https://exyt-api.erayjs.workers.dev"
            buildConfigField("String", "API_BASE_URL", "\"$releaseApiUrl\"")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.multimult)
    implementation(libs.seeker.connect)
    implementation(libs.seeker.connect.compose)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.messaging)
    constraints {
        implementation(libs.androidx.fragment) {
            because("Firebase's Play services dependency needs a Fragment version compatible with Activity Result APIs")
        }
    }
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
