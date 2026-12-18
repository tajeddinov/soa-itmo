%dw 2.0
ns soap http://schemas.xmlsoap.org/soap/envelope/
ns movie urn:itmo:soa:movie:v1

fun request(attrs, data) = {
    soap#Envelope: {
        soap#Body:
            if (attrs.method == "PATCH")
                { movie#updateMovie: {
                    id: attrs.uriParams.id,
                    patch: { oscarsCount: data.oscarsCount }
                } }
            else if (attrs.requestPath == "/movies/genres")
                { movie#getGenres: {
                    (search: attrs.queryParams.search) if (attrs.queryParams.search != null)
                } }
            else
                { movie#getMovies: {
                    (attrs.queryParams.*filter default [] map ((value) -> {filter: value})),
                    (attrs.queryParams.*sort default [] map ((value) -> {sort: value})),
                    (page: attrs.queryParams.page) if (attrs.queryParams.page != null),
                    (size: attrs.queryParams.size) if (attrs.queryParams.size != null)
                } }
    }
}

fun film(item) = {
    id: item.id as Number,
    name: item.name,
    coordinates: { x: item.coordinates.x as Number, y: item.coordinates.y as Number },
    creationDate: item.creationDate,
    oscarsCount: item.oscarsCount as Number,
    (genre: item.genre) if (item.genre != null),
    mpaaRating: item.mpaaRating,
    (screenwriter: item.screenwriter) if (item.screenwriter != null)
}

fun result(code, value) = { status: code, body: write(value, "application/json") }

fun response(message) = do {
    var body = message.soap#Envelope.soap#Body
    var page = body.getMoviesResponse.movies
    var fault = body.Fault
    var detail = fault.detail.MovieFault
    ---
    if (fault != null)
        result(({INVALID_DATA: 400, NOT_FOUND: 404, INVALID_OPERATION: 409})[detail."type" default "UNKNOWN"] default 502,
            {message: fault.faultstring, errors: detail.*errors default []})
    else if (page != null)
        result(200, {
            items: (page.*items default []) map film($),
            page: page.page as Number,
            size: page.size as Number,
            totalElements: page.totalElements as Number,
            totalPages: page.totalPages as Number
        })
    else if (body.getGenresResponse?)
        result(200, {items: body.getGenresResponse.*item default []})
    else
        result(200, film(body.updateMovieResponse.movie))
}
