import com.android.build.api.dsl.ApplicationExtension

dependencies {
    compileOnly(libs.annotation)
}

configure<ApplicationExtension> {
    compileSdk = 36

    defaultConfig {
        // Facebook 585 declares minSdk 30, so nothing below it can run this code.
        minSdk = 30
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
