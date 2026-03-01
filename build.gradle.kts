plugins {
    id("java-library")
}

java {
    sourceCompatibility = JavaVersion.VERSION_1_8
    targetCompatibility = JavaVersion.VERSION_1_8
}

val sdkDir = System.getenv("ANDROID_HOME")
    ?: org.gradle.internal.os.OperatingSystem.current().let { os ->
        if (os.isWindows) "C:/Users/${System.getProperty("user.name")}/AppData/Local/Android/Sdk"
        else "${System.getProperty("user.home")}/Android/Sdk"
    }

val sdkVer = "36"

val outDir = file("./build/pixelpatches")

tasks.register<Exec>("makeDex") {
    dependsOn("jar")

    val d8 = File(sdkDir, "build-tools/$sdkVer.0.0/d8")
    val jarFile = layout.buildDirectory.file("libs/PixelPatchesServer.jar").get().asFile
    val outputJar = File(outDir, "adb_server.dex.jar")

    doFirst {
        outDir.mkdirs()
    }

    commandLine(
        d8.absolutePath,
        "--release",
        "--output", outputJar.absolutePath,
        jarFile.absolutePath
    )
}

dependencies {
    compileOnly(files("$sdkDir/platforms/android-$sdkVer/android.jar"))
}