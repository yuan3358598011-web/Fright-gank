plugins {
    alias(libs.plugins.kotlin.multiplatform)
}

kotlin {
    jvm()

    sourceSets {
        commonMain.dependencies {
            api(project(":core:ports"))
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
    }
}
