plugins {
    id("com.android.application")
}

android {
    namespace = "id.hu.cm390"
    compileSdk = 33

    defaultConfig {
        applicationId = "id.hu.diplay.wireless"
        minSdk = 21
        targetSdk = 28
        versionCode = 152
        versionName = "0.1.148-id.3"
    }

    signingConfigs {
        getByName("debug") {
            enableV1Signing = true
            enableV2Signing = false
            enableV3Signing = false
            enableV4Signing = false
        }
    }

    buildTypes {
        getByName("debug") {
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }
}

val kotlinLib = gradle.gradleHomeDir!!.resolve("lib")
val kotlinRuntime = kotlinLib.resolve("kotlin-stdlib-1.9.23.jar")
val hostJar = layout.buildDirectory.file("bt/host.jar")
val btSources = fileTree("../../src") {
    include("com/shilapi/xcertplay/usbbt/*.kt",
            "com/shilapi/xcertplay/transport/BlockingDuplexByteStream.kt",
            "local/headunit/diplay/WirelessPhoneReconnect.kt")
}
val platformJar = android.sdkDirectory.resolve("platforms/android-33/android.jar")
val compileBluetooth by tasks.registering(JavaExec::class) {
    classpath = fileTree(kotlinLib) { include("*.jar") }
    mainClass.set("org.jetbrains.kotlin.cli.jvm.K2JVMCompiler")
    inputs.files(btSources, kotlinRuntime, platformJar)
    outputs.file(hostJar)
    doFirst { hostJar.get().asFile.parentFile.mkdirs() }
    args("-no-stdlib", "-no-reflect", "-jvm-target", "1.8", "-classpath",
        files(kotlinRuntime, platformJar).asPath, "-d", hostJar.get().asFile.absolutePath)
    args(btSources.files.map { it.absolutePath }.sorted())
}

dependencies {
    implementation(files(hostJar).builtBy(compileBluetooth))
    implementation(files(kotlinRuntime))
}
