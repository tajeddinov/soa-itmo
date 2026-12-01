plugins {
    ear
    `jvm-toolchains`
    alias(libs.plugins.spring.boot) apply false
    alias(libs.plugins.spring.dependency.management) apply false
}

group = "com.itmo.soa"
version = "0.0.1-SNAPSHOT"

val javaVersion = libs.versions.java.get().toInt()

repositories {
    mavenCentral()
}

val swaggerUi: Configuration by configurations.creating

dependencies {
    swaggerUi(libs.swagger.ui)
    deploy(project(path = ":services:movie-web-service", configuration = "webArchive"))
    deploy(project(":services:movie-ejb-service"))
    earlib(project(":lib:contract"))
    earlib(project(":lib:query"))
    earlib(libs.flyway.core)
    earlib(libs.flyway.postgresql)
    earlib(libs.kiwi.consul.client) {
        // Retrofit also brings OkHttp 4, whose classes overlap with the SDK's okhttp-jvm.
        exclude(group = "com.squareup.okhttp3", module = "okhttp")
    }
}

tasks.ear {
    archiveBaseName = "movie-service"
    deploymentDescriptor {
        applicationName = "movie-service"
        displayName = "movie-service"
        module("movie-service-ejb.jar", "ejb")
        webModule("movie-service-web.war", "/")
    }
}

tasks.register<Exec>("deploy-movie-service") {
    description = "Собирает EAR и обновляет movie-service на Helios под s409659"
    group = "deployment"
    val ear = tasks.ear.get().archiveFile.get().asFile
    dependsOn(tasks.ear)
    commandLine("sh", file("deploy/deploy-payara.sh"), ear, "movie-service", "25048")
}

val swaggerSite = tasks.register<Sync>("swagger-site") {
    description = "Собирает локальный Swagger UI со спецификациями docs/*.yaml"
    group = "documentation"
    val specs = fileTree("docs") { include("*.yaml") }
    into(layout.buildDirectory.dir("swagger"))
    from({ swaggerUi.map { zipTree(it) } }) {
        include("META-INF/resources/webjars/swagger-ui/*/**")
        eachFile { path = path.substringAfter("webjars/swagger-ui/").substringAfter("/") }
        includeEmptyDirs = false
    }
    from(specs)
    doLast {
        val urls = specs.files.sortedBy { it.name }.joinToString(",\n") { spec ->
            val title = Regex("""^\s+title:\s*(.+)$""", RegexOption.MULTILINE).find(spec.readText())?.groupValues?.get(1)?.trim() ?: spec.name
            """      { url: "./${spec.name}", name: "${title.replace("\"", "\\\"")}" }"""
        }
        destinationDir.resolve("swagger-initializer.js").writeText(
            """
            |window.onload = function () {
            |  window.ui = SwaggerUIBundle({
            |    urls: [
            |$urls
            |    ],
            |    dom_id: "#swagger-ui",
            |    deepLinking: true,
            |    presets: [SwaggerUIBundle.presets.apis, SwaggerUIStandalonePreset],
            |    plugins: [SwaggerUIBundle.plugins.DownloadUrl],
            |    layout: "StandaloneLayout",
            |  });
            |};
            |""".trimMargin()
        )
    }
}

tasks.register<Exec>("swagger") {
    description = "Локальный Swagger UI для docs/*.yaml на http://localhost:8765"
    group = "documentation"
    dependsOn(swaggerSite)
    val java = javaToolchains.launcherFor { languageVersion = JavaLanguageVersion.of(javaVersion) }
    val site = layout.buildDirectory.dir("swagger")
    commandLine(java.get().executablePath.asFile.path, "-m", "jdk.httpserver", "-p", "8765", "-d", site.get().asFile.path)
}

tasks.register<Exec>("deploy-openapi") {
    description = "Публикует Swagger UI и спецификации на se.ifmo.ru/~s409659/swagger/"
    group = "deployment"
    dependsOn(swaggerSite)
    commandLine(
        "bash", "-o", "pipefail", "-c",
        """COPYFILE_DISABLE=1 tar -C "$1" -cf - . |
            |ssh -l s409659 se 'test "${'$'}HOME" = /home/studs/s409659 &&
            |    mkdir -p "${'$'}HOME/public_html/swagger" && tar -C "${'$'}HOME/public_html/swagger" -xf -'""".trimMargin(),
        "bash", layout.buildDirectory.dir("swagger").get().asFile,
    )
}

tasks.register<Exec>("deploy-frontend") {
    description = "Собирает фронтенд и публикует его на se.ifmo.ru/~s409659/soa/"
    group = "deployment"
    workingDir = file("frontend")
    environment("VITE_METHOD_OVERRIDE", "true")
    val publish = """
        sh -c '
            set -eu
            test "${'$'}HOME" = /home/studs/s409659
            stage=${'$'}(mktemp -d "${'$'}HOME/soa-frontend.XXXXXXXX")
            trap "rm -rf \"${'$'}stage\"" EXIT
            tar -C "${'$'}stage" -xf -
            JAVA_TOOL_OPTIONS="-Xmx64m -XX:ActiveProcessorCount=1 -XX:+UseSerialGC -XX:CompressedClassSpaceSize=64m" \
                /usr/local/openjdk21/bin/keytool -exportcert -rfc -alias movie-service -storepass changeit \
                -keystore "${'$'}HOME/payara7/glassfish/domains/movie-service/config/keystore.p12" \
                -file "${'$'}stage/movie-service.crt"
            chmod -R a+rX "${'$'}stage"
            mkdir -p "${'$'}HOME/public_html/soa"
            cp -R "${'$'}stage/assets" "${'$'}HOME/public_html/soa/"
            cp -R "${'$'}stage/." "${'$'}HOME/public_html/soa/"
        '
    """.trimIndent()
    commandLine(
        "bash", "-o", "pipefail", "-c",
        """npm run build -- --mode helios && cp -R helios/. dist/ &&
            |ssh se-schmunk 'test "${'$'}HOME" = /home/studs/s409909 && cat "${'$'}HOME/tls/oscar-service.crt"' > dist/oscar-service.crt &&
            |COPYFILE_DISABLE=1 tar -C dist -cf - . | ssh se-s "$1" """.trimMargin(),
        "bash", publish,
    )
}

subprojects {
    group = rootProject.group
    version = rootProject.version

    repositories {
        mavenCentral()
    }

    plugins.withType<JavaPlugin> {
        extensions.configure<JavaPluginExtension> {
            toolchain {
                languageVersion = JavaLanguageVersion.of(javaVersion)
            }
        }

        tasks.withType<JavaCompile>().configureEach {
            options.encoding = "UTF-8"
            options.compilerArgs.add("-parameters")
        }

        tasks.withType<Test>().configureEach {
            useJUnitPlatform()
        }
    }
}
