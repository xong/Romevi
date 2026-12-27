plugins {
    alias(libs.plugins.android.application) apply false
    // Wird nicht angewendet (AGP 9 bringt Kotlin mit), legt aber die Kotlin-Version fest.
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
}
