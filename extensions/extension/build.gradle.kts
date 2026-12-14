extension {
    name = "extensions/ytmconnect.mpe"
}

android {
    namespace = "app.morphe.ytmconnect.extension"
    compileSdk = 34

    defaultConfig {
        minSdk = 26
        targetSdk = 34
    }
}

dependencies {
    implementation(libs.annotation)
}
