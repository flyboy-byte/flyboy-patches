import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    // Fails the build if patch code uses JDK APIs that do not exist on Android.
    alias(libs.plugins.animalsniffer)
}

group = "app.morphe"

patches {
    about {
        name = providers.gradleProperty("patchesName").getOrElse("Flyboy Patches")
        description = "Companion patch bundle designed to stack side-by-side with official Morphe Patches"
        source = "git@github.com:flyboy-byte/flyboy-patches.git"
        author = "flyboy-byte"
        contact = "na"
        website = "https://github.com/flyboy-byte/flyboy-patches"
        license = "GNU General Public License v3.0, with additional GPL section 7 requirements"
    }
}

val patchListGeneratorClasspath = configurations.create("patchListGeneratorClasspath")

configurations.compileClasspath {
    attributes {
        attribute(LibraryElements.LIBRARY_ELEMENTS_ATTRIBUTE, objects.named(LibraryElements.JAR))
    }
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(17))
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(libs.guava)
    implementation(libs.morphe.patches.library)

    patchListGeneratorClasspath(libs.gson)

    testImplementation(kotlin("test"))
    testImplementation(libs.kotlinx.coroutines.core)
    testImplementation(libs.protobuf.javalite)
    testRuntimeOnly(libs.junit.jupiter.engine)

    // Android API level 26 is the minimum API the patches are compiled for (see buildAndroid).
    signature(libs.android.api.signature) { artifact { type = "signature" } }
}

animalsniffer {
    sourceSets = listOf(project.sourceSets["main"])
    reportsDir = layout.buildDirectory.dir("reports/animalsniffer").get().asFile
}

tasks {
    test {
        useJUnitPlatform()
    }

    register<JavaExec>("generatePatchesList") {
        description = "Build patch with patch list"
        dependsOn(build)
        classpath = sourceSets["main"].runtimeClasspath + patchListGeneratorClasspath
        mainClass.set("app.morphe.util.PatchListGeneratorKt")
    }

    register<JavaExec>("validateWhatsAppClone") {
        description = "Applies Clone WhatsApp + Share multiple photos to a supplied APK and verifies DEX/manifest"
        group = "verification"
        dependsOn("compileTestKotlin", ":extensions:whatsapp:syncExtension")
        classpath = files(
            sourceSets["main"].output.classesDirs,
            sourceSets["test"].output.classesDirs,
            configurations.testRuntimeClasspath,
            rootProject.file("extensions/whatsapp/build/morphe"),
        )
        mainClass.set("app.morphe.patches.whatsapp.CloneWhatsAppApkBuildKt")
        maxHeapSize = "4g"
        doFirst {
            val apk = providers.gradleProperty("whatsappApk").orNull
                ?: throw GradleException("validateWhatsAppClone requires -PwhatsappApk=/absolute/path/base.apk")
            setArgs(listOf(apk))
        }
    }

    register<JavaExec>("validateWhatsAppShare") {
        description = "Applies Share multiple photos to a supplied WhatsApp APK and verifies its DEX"
        group = "verification"
        dependsOn("compileTestKotlin", ":extensions:whatsapp:syncExtension")
        classpath = files(
            sourceSets["main"].output.classesDirs,
            sourceSets["test"].output.classesDirs,
            configurations.testRuntimeClasspath,
            rootProject.file("extensions/whatsapp/build/morphe"),
        )
        mainClass.set("app.morphe.patches.whatsapp.SharePhotosApkBuildKt")
        maxHeapSize = "4g"
        doFirst {
            val apk = providers.gradleProperty("whatsappApk").orNull
                ?: throw GradleException("validateWhatsAppShare requires -PwhatsappApk=/absolute/path/base.apk")
            setArgs(
                listOf(
                    apk,
                    providers.gradleProperty("whatsappOutput").getOrElse("-"),
                    providers.gradleProperty("whatsappVerification").getOrElse("strict"),
                ),
            )
        }
    }

    // The check task already runs it, but buildAndroid does not depend on check.
    named("buildAndroid") {
        dependsOn("animalsnifferMain")
    }

    publish {
        dependsOn("generatePatchesList")
    }
}
