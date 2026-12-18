package com.itmo.soa.adapter;

import com.itmo.soa.adapter.soap.*;
import jakarta.json.JsonObject;
import jakarta.json.bind.Jsonb;
import jakarta.json.bind.JsonbBuilder;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.net.URI;
import java.util.List;
import java.util.Map;

@Path("/movies")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class MovieResource {
    private static final MovieService SERVICE = new MovieService();
    private static final Jsonb JSON = JsonbBuilder.create();
    private final MoviePortType port = SERVICE.getMoviePort();

    @GET
    public MoviePageResponse list(@QueryParam("filter") List<String> filters,
                                  @QueryParam("sort") List<String> sorts,
                                  @QueryParam("page") String page, @QueryParam("size") String size) throws MovieFault {
        return port.getMovies(filters, sorts, page, size);
    }

    @GET
    @Path("{id}")
    public MovieResponse get(@PathParam("id") int id) throws MovieFault {
        return port.getMovieById(id);
    }

    @POST
    public Response create(CreateMovieRequest input) throws MovieFault {
        MovieResponse movie = port.createMovie(input);
        return Response.created(URI.create("/movies/" + movie.getId())).entity(movie).build();
    }

    @PATCH
    @Path("{id}")
    public MovieResponse patch(@PathParam("id") int id, JsonObject input) throws MovieFault {
        if (input == null || input.containsKey("id") || input.containsKey("creationDate")) {
            throw new BadRequestException("Некорректное тело запроса");
        }
        MoviePatch patch = new MoviePatch();
        ObjectFactory factory = new ObjectFactory();
        patch.setName(field(input, "name", String.class));
        patch.setCoordinates(field(input, "coordinates", CoordinatesDto.class));
        patch.setOscarsCount(field(input, "oscarsCount", Integer.class));
        patch.setMpaaRating(field(input, "mpaaRating", String.class));
        // Missing and explicitly null values have distinct SOAP representations.
        if (input.containsKey("genre")) {
            patch.setGenre(factory.createMoviePatchGenre(field(input, "genre", String.class)));
        }
        if (input.containsKey("screenwriter")) {
            patch.setScreenwriter(factory.createMoviePatchScreenwriter(field(input, "screenwriter", PersonDto.class)));
        }
        return port.updateMovie(id, patch);
    }

    private static <T> T field(JsonObject input, String key, Class<T> type) {
        if (!input.containsKey(key) || input.isNull(key)) {
            return null;
        }
        try {
            return JSON.fromJson(input.get(key).toString(), type);
        } catch (jakarta.json.bind.JsonbException e) {
            throw new BadRequestException("Некорректное поле " + key, e);
        }
    }

    @DELETE
    @Path("{id}")
    public void delete(@PathParam("id") int id) throws MovieFault {
        port.deleteMovie(id);
    }

    @DELETE
    @Path("by-genre/{genre}")
    public Map<String, Integer> deleteByGenre(@PathParam("genre") String genre) throws MovieFault {
        return Map.of("deletedCount", port.deleteMoviesByGenre(genre));
    }

    @GET
    @Path("genres")
    public Map<String, List<String>> getGenres(@QueryParam("search") String search) {
        return Map.of("items", port.getGenres(search));
    }

    @GET
    @Path("mpaa-ratings")
    public Map<String, List<String>> getMpaaRatings(@QueryParam("search") String search) {
        return Map.of("items", port.getMpaaRatings(search));
    }

    @GET
    @Path("colors")
    public Map<String, List<String>> getColors(@QueryParam("search") String search) {
        return Map.of("items", port.getColors(search));
    }

    @GET
    @Path("countries")
    public Map<String, List<String>> getCountries(@QueryParam("search") String search) {
        return Map.of("items", port.getCountries(search));
    }
}
