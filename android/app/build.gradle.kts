import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val depthApiUrl = (project.findProperty("DEPTH_API_URL") as? String).orEmpty()
val depthApiKey = (project.findProperty("DEPTH_API_KEY") as? String).orEmpty()
val depthSceneType = (project.findProperty("DEPTH_SCENE_TYPE") as? String).orEmpty().ifBlank { "indoor" }
val sceneApiUrl = ((project.findProperty("SCENE_API_URL") as? String) ?: System.getenv("SCENE_API_URL")).orEmpty()
val sceneApiKey = ((project.findProperty("SCENE_API_KEY") as? String) ?: System.getenv("SCENE_API_KEY")).orEmpty()


android {
    namespace = "org.aiguardian.mobile"
    compileSdk = 36

    defaultConfig {
        applicationId = "org.aiguardian.mobile"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"

        buildConfigField("String", "DEPTH_API_URL", "\"${depthApiUrl.replace("\\", "\\\\").replace("\"", "\\\"")}\"")
        buildConfigField("String", "DEPTH_API_KEY", "\"${depthApiKey.replace("\\", "\\\\").replace("\"", "\\\"")}\"")
        buildConfigField("String", "DEPTH_SCENE_TYPE", "\"${depthSceneType}\"")
        buildConfigField("String", "SCENE_API_URL", "\"${sceneApiUrl.replace("\\", "\\\\").replace("\"", "\\\"")}\"")
        buildConfigField("String", "SCENE_API_KEY", "\"${sceneApiKey.replace("\\", "\\\\").replace("\"", "\\\"")}\"")
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_17
    }
}

dependencies {
    val cameraXVersion = "1.6.2"
    val activityVersion = "1.13.0"
    val lifecycleVersion = "2.10.0"
    val composeVersion = "1.11.4"

    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.activity:activity-compose:$activityVersion")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:$lifecycleVersion")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:$lifecycleVersion")

    implementation("androidx.compose.ui:ui:$composeVersion")
    implementation("androidx.compose.ui:ui-tooling-preview:$composeVersion")
    implementation("androidx.compose.foundation:foundation:$composeVersion")
    implementation("androidx.compose.material3:material3:1.4.0")
    implementation("androidx.compose.material:material-icons-extended:1.7.8")

    implementation("androidx.camera:camera-core:$cameraXVersion")
    implementation("androidx.camera:camera-camera2:$cameraXVersion")
    implementation("androidx.camera:camera-lifecycle:$cameraXVersion")
    implementation("androidx.camera:camera-view:$cameraXVersion")
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.31.1")
    implementation("com.google.ai.edge.litertlm:litertlm-android:0.19.1")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")

    debugImplementation("androidx.compose.ui:ui-tooling:$composeVersion")
}
