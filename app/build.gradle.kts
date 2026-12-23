import java.util.Properties

plugins {
    id("com.android.application")

    alias(
        libs.plugins.google.services
    )
}

/*
 * Google Books API key को project की local.properties file से पढ़ा जाता है।
 *
 * local.properties सामान्यतः Git repository में commit नहीं होती।
 * Key उपलब्ध न होने पर empty value उपयोग होगी, जिससे project build
 * होना बंद नहीं होगा और Open Library fallback काम कर सकेगी।
 */
val localProperties =
    Properties().apply {
        val localPropertiesFile =
            rootProject.file(
                "local.properties"
            )

        if (localPropertiesFile.exists()) {
            localPropertiesFile
                .inputStream()
                .use { inputStream ->
                    load(
                        inputStream
                    )
                }
        }
    }

val cloudflareWorkerUrl = localProperties.getProperty("CLOUDFLARE_STUDY_WORKER_URL", "").trim()
require(cloudflareWorkerUrl.isEmpty() ||
    Regex("https://[a-z0-9-]+[.][a-z0-9-]+[.]workers[.]dev/ask").matches(cloudflareWorkerUrl)) {
    "CLOUDFLARE_STUDY_WORKER_URL must be a Cloudflare workers.dev HTTPS URL ending in /ask."
}

val googleBooksApiKey =
    localProperties
        .getProperty(
            "GOOGLE_BOOKS_API_KEY",
            ""
        )
        .trim()

/*
 * BuildConfig String के लिए backslash और quotation marks को safely
 * escape किया जाता है।
 */
val escapedGoogleBooksApiKey =
    googleBooksApiKey
        .replace(
            "\\",
            "\\\\"
        )
        .replace(
            "\"",
            "\\\""
        )

// Optional isolated pairing test service. No credentials or project configuration committed.
fun integrationValue(key: String): String = localProperties.getProperty(key, "").trim()
    .replace("\\", "\\\\").replace("\"", "\\\"")
// Private pilot ID file is never tracked. Normal builds never read it.
val ownerPilotRequested = providers.gradleProperty("controlledOwnerPilot").orElse("false").get() == "true"
val ownerPilotProperties = Properties()
if (ownerPilotRequested) {
    val pilotFile = rootProject.file("owner-pilot.local.properties")
    require(pilotFile.isFile) { "Private owner pilot configuration missing" }
    pilotFile.inputStream().use { ownerPilotProperties.load(it) }
    listOf("FAMILY_ID", "SHARED_UID").forEach { name ->
        require(Regex("[A-Za-z0-9_-]{1,128}").matches(ownerPilotProperties.getProperty(name, ""))) {
            "Invalid private owner pilot configuration: $name"
        }
    }
}

android {
    namespace =
        "com.tridev.studysaathi"

    compileSdk =
        36

    defaultConfig {
        applicationId =
            "com.tridev.studysaathi"

        minSdk =
            26

        targetSdk =
            36

        versionCode =
            1

        versionName =
            "1.0"

        testInstrumentationRunner =
            "androidx.test.runner.AndroidJUnitRunner"

        buildConfigField("boolean", "DIGITAL_STUDY_LIVE_PILOT_ENABLED", "false")
        listOf("FAMILY_ID", "SHARED_UID").forEach { name ->
            buildConfigField("String", "DIGITAL_STUDY_LIVE_PILOT_$name", "\"\"")
        }
        buildConfigField("boolean", "DIGITAL_STUDY_CONFIGURED", (localProperties.getProperty("DIGITAL_STUDY_ENABLE", "false") == "true").toString())
        buildConfigField("boolean", "DIGITAL_STUDY_RELEASE_TEST", (localProperties.getProperty("DIGITAL_STUDY_RELEASE_TEST", "false") == "true").toString())
        // Private pilot stays off until explicit endpoint authorization and local opt-in.
        buildConfigField("boolean", "DIGITAL_STUDY_PRIVATE_RELEASE_TRANSPORT", (localProperties.getProperty("DIGITAL_STUDY_PRIVATE_RELEASE_TRANSPORT", "false") == "true").toString())
        val privateReleaseOrigin = "https://family-registry-release-test.study-saathi-tridev-ai.workers.dev"
        buildConfigField("String", "DIGITAL_STUDY_PRIVATE_RELEASE_ORIGIN", "\""+(if (integrationValue("DIGITAL_STUDY_PRIVATE_RELEASE_ORIGIN") == privateReleaseOrigin) privateReleaseOrigin else "")+"\"")
        listOf("PROJECT_ID", "APP_ID", "API_KEY", "TEST_EMAIL_SHA256").forEach { name ->
            buildConfigField("String", "DIGITAL_STUDY_$name", "\"${integrationValue("DIGITAL_STUDY_$name")}\"")
        }

        /*
         * Java code में यह value आगे ऐसे उपलब्ध होगी:
         *
         * BuildConfig.GOOGLE_BOOKS_API_KEY
         *
         * API key खाली होने पर Google Books anonymous request के बाद
         * Open Library fallback उपलब्ध रहेगी।
         */
        buildConfigField("String", "CLOUDFLARE_STUDY_WORKER_URL", "\"$cloudflareWorkerUrl\"")

        buildConfigField(
            "String",
            "GOOGLE_BOOKS_API_KEY",
            "\"$escapedGoogleBooksApiKey\""
        )
    }

    buildTypes {
        debug {
            /*
             * Debug build:
             *
             * Firebase App Check का Debug provider उपयोग करेगा।
             * Debug token code या repository में save नहीं किया जाएगा।
             */
            isMinifyEnabled =
                false
        }

        release {
            // Explicit opt-in only on the private release build; do not change signing or app ID.
            if (ownerPilotRequested) {
                buildConfigField("boolean", "DIGITAL_STUDY_LIVE_PILOT_ENABLED", "true")
                listOf("FAMILY_ID", "SHARED_UID").forEach { name ->
                    buildConfigField("String", "DIGITAL_STUDY_LIVE_PILOT_$name", "\""+ownerPilotProperties.getProperty(name)+"\"")
                }
            }
            /*
             * Release build:
             *
             * Firebase App Check का Play Integrity provider उपयोग करेगा।
             */
            isMinifyEnabled =
                false

            proguardFiles(
                getDefaultProguardFile(
                    "proguard-android-optimize.txt"
                ),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility =
            JavaVersion.VERSION_11

        targetCompatibility =
            JavaVersion.VERSION_11
    }

    buildFeatures {
        viewBinding =
            true

        /*
         * GOOGLE_BOOKS_API_KEY और BuildConfig.DEBUG access के लिए
         * BuildConfig generation enabled रहेगी।
         */
        buildConfig =
            true
    }
}

dependencies {
    implementation("com.google.zxing:core:3.5.3")
    implementation("com.google.android.gms:play-services-mlkit-document-scanner:16.0.0")
    implementation("com.google.mlkit:digital-ink-recognition:19.0.0")

    implementation(
        "androidx.appcompat:appcompat:1.7.0"
    )

    implementation(
        "com.google.android.material:material:1.12.0"
    )

    implementation(
        "androidx.activity:activity:1.9.1"
    )

    implementation(
        "androidx.constraintlayout:constraintlayout:2.1.4"
    )

    implementation(
        "androidx.recyclerview:recyclerview:1.3.2"
    )

    implementation(
        "androidx.cardview:cardview:1.0.0"
    )

    implementation(
        "androidx.room:room-runtime:2.8.4"
    )

    annotationProcessor(
        "androidx.room:room-compiler:2.8.4"
    )

    implementation(
        "androidx.work:work-runtime:2.11.2"
    )

    /*
     * ML Kit Latin Text Recognition.
     *
     * English text, numbers, publisher names, book titles,
     * class information और ISBN text के लिए।
     */
    implementation(
        "com.google.mlkit:text-recognition:16.0.1"
    )

    /*
     * ML Kit Devanagari Text Recognition.
     *
     * Hindi और Sanskrit text के लिए।
     */
    implementation(
        "com.google.mlkit:text-recognition-devanagari:16.0.1"
    )

    /*
     * ML Kit Barcode Scanning.
     *
     * ISBN, EAN-13, EAN-8, UPC और दूसरे supported
     * book barcodes के लिए।
     */
    implementation(
        "com.google.mlkit:barcode-scanning:17.3.0"
    )

    /*
     * Firebase BoM सभी Firebase Android libraries के compatible
     * versions manage करता है।
     */
    implementation(
        platform(
            libs.firebase.bom
        )
    )

    /*
     * Study Saathi cloud accounts के लिए Firebase Authentication।
     */
    implementation(
        libs.firebase.auth
    )

    /*
     * Official Android Credential Manager based Google account sign-in.
     */
    implementation("androidx.credentials:credentials:1.3.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.3.0")
    implementation("com.google.android.gms:play-services-auth:22.0.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")

    /*
     * Cloud backup और synchronization के लिए Cloud Firestore।
     */
    implementation(
        libs.firebase.firestore
    )

    /*
     * Firebase AI Logic SDK.
     *
     * Text, Image और conversational AI request भेजने के लिए।
     */
    implementation(
        "com.google.firebase:firebase-ai"
    )

    /*
     * Production / Release App Check provider.
     *
     * Release build में Play Integrity का उपयोग किया जाएगा।
     */
    implementation(
        "com.google.firebase:firebase-appcheck-playintegrity"
    )

    /*
     * Local development App Check provider.
     *
     * यह केवल BuildConfig.DEBUG true होने पर initialize किया जाएगा।
     * कोई debug token source code में hardcode नहीं होगा।
     */
    implementation(
        "com.google.firebase:firebase-appcheck-debug"
    )

    /*
     * Firebase AI Logic Java one-shot operations के लिए।
     *
     * GenerativeModelFutures और ListenableFuture इसी library
     * का उपयोग करते हैं।
     */
    implementation(
        "com.google.guava:guava:31.0.1-android"
    )

    /*
     * Firebase AI Logic Java streaming operations के लिए।
     */
    implementation(
        "org.reactivestreams:reactive-streams:1.0.4"
    )

    testImplementation(
        "junit:junit:4.13.2"
    )

    androidTestImplementation(
        "androidx.test.ext:junit:1.2.1"
    )

    androidTestImplementation(
        "androidx.test.espresso:espresso-core:3.6.1"
    )
}

