rootProject.name = "soa-itmo"

include(
    ":lib:contract",
    ":lib:query",
    ":services:movie-service",
    ":services:movie-rest-adapter",
    ":services:oscar-service",
)
