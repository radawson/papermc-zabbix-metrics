plugins {
    java
}

group = "dev.radawson"
version = "1.1.0"

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(25))
    }
}

repositories {
    mavenCentral {
        content {
            excludeGroup("io.papermc.paper")
        }
    }
    maven("https://repo.papermc.io/repository/maven-public/")
}

dependencies {
    val paperApi = "io.papermc.paper:paper-api:26.3.build.273-stable"
    compileOnly(paperApi)
    testImplementation(paperApi)
    testImplementation(platform("org.junit:junit-bom:5.11.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    testImplementation("com.google.code.gson:gson:2.11.0")
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release.set(25)
}

tasks.processResources {
    filteringCharset = "UTF-8"
    val pluginVersion = project.version.toString()
    filesMatching("plugin.yml") {
        expand("version" to pluginVersion)
    }
}

tasks.test {
    useJUnitPlatform()
    testLogging {
        events("passed", "skipped", "failed")
    }
}

tasks.jar {
    archiveBaseName.set("papermc-zabbix-metrics")
    manifest {
        attributes(
            "Implementation-Title" to "papermc-zabbix-metrics",
            "Implementation-Version" to project.version.toString(),
        )
    }
}
