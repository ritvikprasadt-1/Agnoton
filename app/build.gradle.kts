import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.detekt)
    alias(libs.plugins.ktlint)
}

android {
    namespace = "com.agnoton.app"
    compileSdk =
        libs.versions.compileSdk
            .get()
            .toInt()

    defaultConfig {
        val canvasPreview = providers.gradleProperty("agnotonCanvasPreview").orNull == "true"
        applicationId = if (canvasPreview) "com.agnoton.app.offline82preview" else "com.agnoton.app"
        minSdk =
            libs.versions.minSdk
                .get()
                .toInt()
        targetSdk =
            libs.versions.targetSdk
                .get()
                .toInt()
        versionCode = 13
        versionName = "0.8.2"
        buildConfigField("boolean", "CANVAS_EXAMPLES", canvasPreview.toString())
        val gateway = providers.gradleProperty("agnotonGatewayUrl").orNull.orEmpty()
        require(gateway.matches(Regex("""[A-Za-z0-9:/.-]*"""))) { "Expected a plain HTTPS base URL" }
        buildConfigField("String", "GATEWAY_URL", "\"" + gateway + "\"")
    }

    flavorDimensions += "distribution"
    productFlavors {
        create("play") {
            dimension = "distribution"
        }
        create("power") {
            dimension = "distribution"
            applicationIdSuffix = ".power"
        }
    }

    sourceSets.getByName("main").assets.srcDirs(
        rootProject.file("canvas/web"),
        layout.buildDirectory.dir("generated/canvasAssets"),
    )

    buildFeatures {
        compose = true
        buildConfig = true
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            if (providers.gradleProperty("phase0SmokeSigning").orNull == "true") {
                signingConfig = signingConfigs.getByName("debug")
            }
        }
    }

    lint {
        warningsAsErrors = true
        disable += setOf("AndroidGradlePluginVersion", "GradleDependency", "NewerVersionAvailable", "OldTargetApi")
    }
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_1_8) }
}

detekt {
    buildUponDefaultConfig = true
    config.setFrom(rootProject.file("config/detekt.yml"))
}

dependencies {
    implementation(project(":core:design"))
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material3)
    implementation(libs.activity.compose)
    implementation(libs.splashscreen)
    implementation(libs.navigation.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel.ktx)
    implementation(libs.datastore)
    implementation(libs.serialization.json)
    implementation(libs.okhttp)
    implementation(libs.jsoup)
    implementation(libs.compose.icons)
    implementation(libs.webkit)
    implementation(libs.litert.lm)
    implementation(libs.room.runtime)
    implementation(libs.work.runtime)
    ksp(libs.room.compiler)
    testImplementation(libs.junit)
}

val canvasRoot = rootProject.layout.projectDirectory.dir("canvas")
val installCanvasPackages by tasks.registering(Exec::class) {
    workingDir(canvasRoot)
    commandLine("npm", "ci", "--no-audit", "--no-fund")
    inputs.files(canvasRoot.file("package.json"), canvasRoot.file("package-lock.json"))
    outputs.file(canvasRoot.file("node_modules/.package-lock.json"))
}

val bundleCanvasAssets by tasks.registering(Exec::class) {
    dependsOn(installCanvasPackages)
    workingDir(canvasRoot)
    val output = layout.buildDirectory.dir("generated/canvasAssets/explainer")
    commandLine("npm", "run", "bundle", "--", output.get().asFile.absolutePath)
    inputs.dir(canvasRoot.dir("tools"))
    inputs.file(canvasRoot.file("package-lock.json"))
    outputs.dir(output)
    doFirst { delete(output) }
}

tasks.named("preBuild") {
    dependsOn(bundleCanvasAssets)
}

ksp {
    arg(
        "room.schemaLocation",
        layout.projectDirectory
            .dir("schemas")
            .asFile.absolutePath,
    )
}
