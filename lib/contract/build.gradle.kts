plugins {
    `java-library`
}

dependencies {
    compileOnlyApi(libs.jaxb.api)
    compileOnly(libs.lombok)
    annotationProcessor(libs.lombok)
    compileOnly(libs.jakarta.validation.api)
    compileOnly(libs.jakarta.ws.rs.api)
}
