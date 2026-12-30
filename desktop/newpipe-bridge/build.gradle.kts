plugins {
    java
}

group = "io.github.ytfloss"
version = "1.0.0"

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

dependencies {
    implementation("com.github.teamnewpipe:NewPipeExtractor:v0.26.5")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.grack:nanojson:1.8")
}

tasks.register<Copy>("copyBridgeDist") {
    dependsOn(tasks.jar)
    val outDir = layout.projectDirectory.dir("../bin/newpipe")
    doFirst {
        outDir.asFile.deleteRecursively()
        outDir.asFile.mkdirs()
    }
    from(tasks.jar.map { it.archiveFile }) {
        rename { "newpipe-bridge.jar" }
    }
    from(configurations.runtimeClasspath) {
        into("lib")
    }
    into(outDir)
}
