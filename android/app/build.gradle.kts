plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
val endpoint = (System.getenv("LINIYA_API_URL") ?: "https://render-next-chat.onrender.com").trimEnd('/')
require(Regex("https://[a-zA-Z0-9.-]+(:[0-9]+)?").matches(endpoint)) { "LINIYA_API_URL must use HTTPS" }
android {
 namespace = "app.liniya.chat"; compileSdk = 35
 defaultConfig {
  applicationId = "app.liniya.chat"; minSdk = 26; targetSdk = 34
  versionCode = 2; versionName = "1.1.0"
  buildConfigField("String", "API_URL", "\""+endpoint.replace("\"","\\\"")+"\"")
 }
 buildFeatures { buildConfig = true }
 buildTypes { release { isMinifyEnabled = false; signingConfig = signingConfigs.getByName("debug") } }
 compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
 kotlinOptions { jvmTarget = "17" }
}
dependencies { implementation("io.github.webrtc-sdk:android:150.7871.10") }
