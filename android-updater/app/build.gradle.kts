plugins {
    id("com.android.application")
}

val prepareUpdaterRuntime by tasks.registering {
    val source = layout.projectDirectory.file("../../android/dist/tskskinswap.js")
    val destination = layout.buildDirectory.file("generated/updater-assets/tskskinswap.js")
    inputs.file(source)
    outputs.file(destination)
    doLast {
        val data = source.asFile.readBytes()
        var newlineCount = 0
        var payloadStart = -1
        for (index in data.indices) {
            if (data[index] == '\n'.code.toByte()) {
                newlineCount++
                if (newlineCount == 3) {
                    payloadStart = index + 1
                    break
                }
            }
        }
        check(payloadStart > 0) { "Android runtime is not a Frida bundle" }
        val output = destination.get().asFile
        output.parentFile.mkdirs()
        output.writeBytes(data.copyOfRange(payloadStart, data.size))
    }
}

android {
    namespace = "io.github.yayimiko.tskskinswap.updater"
    compileSdk = 35

    buildFeatures {
        buildConfig = true
    }

    defaultConfig {
        applicationId = "io.github.yayimiko.tskskinswap.updater"
        minSdk = 30
        targetSdk = 35
        versionCode = 60000
        versionName = "0.6.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    sourceSets["main"].assets.srcDir(layout.buildDirectory.dir("generated/updater-assets"))

    testOptions {
        unitTests.all { test ->
            project.findProperty("sampleDex")?.toString()?.let { sample ->
                test.systemProperty("tskskinswap.sampleDex", sample)
            }
            project.findProperty("legacyDex")?.toString()?.let { sample ->
                test.systemProperty("tskskinswap.legacyDex", sample)
            }
        }
    }
}

tasks.named("preBuild").configure { dependsOn(prepareUpdaterRuntime) }

dependencies {
    implementation("androidx.core:core:1.15.0")
    implementation("com.android.tools.build:apksig:8.7.3")
    implementation("com.android:zipflinger:8.7.3")
    implementation("com.google.guava:guava:33.3.1-android")
    implementation("org.smali:dexlib2:2.5.2")
    implementation("org.tukaani:xz:1.10")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
