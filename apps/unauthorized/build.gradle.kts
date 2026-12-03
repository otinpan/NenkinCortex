plugins { id("com.android.application") }
android {
    namespace = "com.nenkincortex.unauthorized"
    compileSdk = 35
    buildToolsVersion = "35.0.0"
    signingConfigs {
        create("untrustedTest") {
            storeFile = rootProject.file(".gradle/phase04-untrusted.keystore")
            storePassword = "android"
            keyAlias = "untrusted-test"
            keyPassword = "android"
        }
    }
    buildTypes { getByName("debug") { signingConfig = signingConfigs.getByName("untrustedTest") } }
    defaultConfig {
        applicationId = "com.nenkincortex.unauthorized"
        minSdk = 31
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
dependencies { implementation(project(":sample-ui")) }

// Disposable negative-test key. Never reuse as a trusted/release signing key.
val generateTestKey by tasks.registering(Exec::class) {
    val output = rootProject.file(".gradle/phase04-untrusted.keystore")
    outputs.file(output)
    onlyIf { !output.exists() }
    doFirst { output.parentFile.mkdirs() }
    commandLine("${System.getProperty("java.home")}/bin/keytool", "-genkeypair", "-noprompt",
        "-keystore", output.absolutePath, "-storepass", "android", "-keypass", "android",
        "-alias", "untrusted-test", "-dname", "CN=Nenkin Untrusted Test", "-keyalg", "RSA", "-validity", "3650")
}
tasks.matching { it.name == "preDebugBuild" }.configureEach { dependsOn(generateTestKey) }

