plugins {
    id("org.jetbrains.kotlin.multiplatform")
}

kotlin {
    js {
        browser {
            commonWebpackConfig {
                outputFileName = "inky.js"
            }
        }
        binaries.executable()
    }

    sourceSets {
        jsMain {
            dependencies {
                implementation(project(":shared"))
            }
            resources.srcDir("../src/main/resources")
        }
    }
}