plugins {
    java
    alias(libs.plugins.spring.boot)
    alias(libs.plugins.spring.dependency.management)
}

dependencies {
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation(platform(libs.spring.cloud.bom))
    implementation(libs.spring.cloud.consul.discovery)
    implementation(project(":lib:contract"))
    implementation(project(":lib:query"))
}

tasks.bootJar {
    archiveFileName = "oscar-service.jar"
}

tasks.jar {
    enabled = false
}

tasks.register<Exec>("deploy-oscar-service") {
    description = "Собирает Spring Boot JAR и обновляет экземпляры Oscar на se-schmunk"
    group = "deployment"
    val jar = tasks.bootJar.get().archiveFile.get().asFile
    dependsOn(tasks.bootJar)
    commandLine("sh", rootProject.file("deploy/deploy-oscar.sh"), jar)
}
