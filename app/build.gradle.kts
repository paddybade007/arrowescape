plugins { id("com.android.application") }

val leaderboardUrl = "https://script.google.com/macros/s/AKfycbzeQcQuDJK_f8292gd8JrcNrNecbViKXjrDPPOFBj1Q3WIBoDvFI_OnMntBzyOUHkNtew/exec"
require(leaderboardUrl.isEmpty() || leaderboardUrl.matches(Regex("https://script\\.google\\.com/macros/s/[A-Za-z0-9_-]+/exec"))) {
    "leaderboardUrl must be an HTTPS Google Apps Script deployment URL ending in /exec"
}

android {
 buildFeatures { buildConfig = true }
 namespace = "com.paddy.ropeescape"
 compileSdk = 36
 defaultConfig {
     applicationId = "com.paddy.ropeescape"
     buildConfigField("String", "LEADERBOARD_URL", "\"$leaderboardUrl\"")
     minSdk = 24
     targetSdk = 36
     versionCode = 7
     versionName = "1.7.0"
     testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
 }
 compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
}

dependencies {
    implementation("androidx.activity:activity:1.11.0")
    implementation("androidx.recyclerview:recyclerview:1.4.0")
    implementation("androidx.work:work-runtime:2.11.1")
    implementation("com.squareup.retrofit2:retrofit:3.0.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.google.code.gson:gson:2.13.2")

    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.test:runner:1.7.0")
}
