plugins {
    war
}

val wsimport = configurations.create("wsimport")

dependencies {
    compileOnly(libs.jakartaee.api)
    compileOnly(libs.jaxws.api)
    wsimport("com.sun.xml.ws:jaxws-tools:4.0.3")
}

val generated = layout.buildDirectory.dir("generated/sources/wsimport")
val generateClient = tasks.register<JavaExec>("generateClient") {
    val wsdl = file("src/main/resources/wsdl")
    inputs.dir(wsdl)
    outputs.dir(generated)
    classpath = wsimport
    mainClass.set("com.sun.tools.ws.WsImport")
    doFirst { generated.get().asFile.mkdirs() }
    args("-keep", "-Xnocompile", "-s", generated.get().asFile,
        "-p", "com.itmo.soa.adapter.soap", "-wsdllocation", "/wsdl/MovieService.wsdl",
        wsdl.resolve("MovieService.wsdl"))
}

sourceSets.main {
    java.srcDir(generateClient)
}
