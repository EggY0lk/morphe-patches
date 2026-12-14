extension {
    name = "extensions/ytconnect.mpe"
}

android {
    namespace = "app.template.extension"
    compileSdk = 34

    defaultConfig {
        minSdk = 26
        targetSdk = 34
    }
}

dependencies {
    implementation(libs.annotation)
}
