import com.android.build.api.dsl.ApplicationExtension

dependencies {
    compileOnly(libs.annotation)
}

configure<ApplicationExtension> {
    compileSdk = 36

    defaultConfig {
        // Pixel Camera declares minSdk 37, but the extension only uses APIs available
        // since 21. Keep this low so the same extension merges into any Pixel Camera build.
        minSdk = 26
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
