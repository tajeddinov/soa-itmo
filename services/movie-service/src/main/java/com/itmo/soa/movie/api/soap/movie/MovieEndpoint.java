package com.itmo.soa.movie.api.soap.movie;

import com.itmo.soa.contract.error.ErrorType;
import com.itmo.soa.contract.error.exception.ServiceException;
import com.itmo.soa.contract.error.response.FieldError;
import com.itmo.soa.contract.request.movie.CreateMovieRequest;
import com.itmo.soa.contract.request.movie.UpdateMovieRequest;
import com.itmo.soa.contract.response.movie.MoviePageResponse;
import com.itmo.soa.contract.response.movie.MovieResponse;
import com.itmo.soa.movie.api.soap.movie.mapper.MovieResponseMapper;
import com.itmo.soa.movie.domain.movie.model.*;
import com.itmo.soa.movie.domain.movie.service.MovieRequestMapper;
import com.itmo.soa.movie.domain.movie.service.MovieService;
import com.wdbt.query.jaxrs.QueryParameters;
import jakarta.enterprise.context.Dependent;
import jakarta.inject.Inject;
import jakarta.jws.WebMethod;
import jakarta.jws.WebParam;
import jakarta.jws.WebResult;
import jakarta.jws.WebService;
import jakarta.validation.Validator;

import java.util.List;
import java.util.function.Supplier;

@Dependent
@WebService(name = "MoviePortType", serviceName = "MovieService", portName = "MoviePort",
        targetNamespace = MovieEndpoint.NAMESPACE)
public class MovieEndpoint {
    static final String NAMESPACE = "urn:itmo:soa:movie:v1";

    @Inject
    MovieService movieService;

    @Inject
    Validator validator;

    @WebMethod
    @WebResult(name = "movies")
    public MoviePageResponse getMovies(@WebParam(name = "filter") List<String> filters,
                                       @WebParam(name = "sort") List<String> sorts,
                                       @WebParam(name = "page") String page,
                                       @WebParam(name = "size") String size) throws MovieFault {
        QueryParameters query = new QueryParameters(filters, sorts, page, size);
        return invoke(() -> MovieResponseMapper.toResponse(movieService.getMoviesPage().execute(query)));
    }

    @WebMethod
    @WebResult(name = "movie")
    public MovieResponse getMovieById(@WebParam(name = "id") int id) throws MovieFault {
        validateId(id);
        return invoke(() -> MovieResponseMapper.toResponse(movieService.getMovieById().execute(id)));
    }

    @WebMethod
    @WebResult(name = "movie")
    public MovieResponse createMovie(@WebParam(name = "movie") CreateMovieRequest movie) throws MovieFault {
        validate(movie);
        return invoke(() -> MovieResponseMapper.toResponse(movieService.createMovie().execute(movie)));
    }

    @WebMethod
    @WebResult(name = "movie")
    public MovieResponse updateMovie(@WebParam(name = "id") int id,
                                     @WebParam(name = "patch") MoviePatch patch) throws MovieFault {
        validateId(id);
        UpdateMovieRequest request = patch == null ? null : patch.toRequest();
        validate(request);
        return invoke(() -> MovieResponseMapper.toResponse(movieService.patchMovie().execute(id, request)));
    }

    @WebMethod
    public void deleteMovie(@WebParam(name = "id") int id) throws MovieFault {
        validateId(id);
        invoke(() -> {
            movieService.deleteMovie().execute(id);
            return null;
        });
    }

    @WebMethod
    @WebResult(name = "deletedCount")
    public int deleteMoviesByGenre(@WebParam(name = "genre") String genre) throws MovieFault {
        if (genre == null) {
            throw invalid(List.of(FieldError.path("genre", null, "Поле обязательно")));
        }
        return invoke(() -> movieService.deleteMoviesByGenre().execute(MovieRequestMapper.genreFromPath(genre)));
    }

    @WebMethod
    @WebResult(name = "item")
    public List<String> getGenres(@WebParam(name = "search") String search) {
        return dictionary(MovieGenre.class, search);
    }

    @WebMethod
    @WebResult(name = "item")
    public List<String> getCountries(@WebParam(name = "search") String search) {
        return dictionary(Country.class, search);
    }

    @WebMethod
    @WebResult(name = "item")
    public List<String> getColors(@WebParam(name = "search") String search) {
        return dictionary(Color.class, search);
    }

    @WebMethod
    @WebResult(name = "item")
    public List<String> getMpaaRatings(@WebParam(name = "search") String search) {
        return dictionary(MpaaRating.class, search);
    }

    private <E extends Enum<E>> List<String> dictionary(Class<E> type, String search) {
        return movieService.searchDictionary().execute(type, search).stream().map(Enum::name).toList();
    }

    private void validateId(int id) throws MovieFault {
        if (id <= 0) {
            throw invalid(List.of(FieldError.path("id", id, "id должен быть положительным целым числом")));
        }
    }

    private void validate(Object request) throws MovieFault {
        if (request == null) {
            throw invalid(List.of(FieldError.body("movie", null, "Поле обязательно")));
        }
        List<FieldError> errors = validator.validate(request).stream()
                .map(v -> FieldError.body(v.getPropertyPath().toString(), v.getInvalidValue(), v.getMessage()))
                .toList();
        if (!errors.isEmpty()) {
            throw invalid(errors);
        }
    }

    private static MovieFault invalid(List<FieldError> errors) {
        return new MovieFault("Некорректные данные", new MovieFault.Detail(ErrorType.INVALID_DATA, errors));
    }

    private static <T> T invoke(Supplier<T> operation) throws MovieFault {
        try {
            return operation.get();
        } catch (ServiceException e) {
            throw new MovieFault(e.getMessage(), new MovieFault.Detail(e.type(), e.errors()));
        } catch (MovieRuleViolationException e) {
            throw invalid(List.of(FieldError.body(e.field(), e.rejectedValue(), e.getMessage())));
        }
    }
}
