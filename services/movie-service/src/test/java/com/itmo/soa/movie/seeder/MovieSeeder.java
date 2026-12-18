package com.itmo.soa.movie.seeder;

import com.itmo.soa.movie.domain.movie.model.Color;
import com.itmo.soa.movie.domain.movie.model.Country;
import com.itmo.soa.movie.domain.movie.model.MovieGenre;
import com.itmo.soa.movie.domain.movie.model.MpaaRating;
import com.itmo.soa.contract.request.movie.CoordinatesDto;
import com.itmo.soa.contract.request.movie.CreateMovieRequest;
import com.itmo.soa.contract.request.movie.PersonDto;
import com.itmo.soa.contract.response.movie.MovieResponse;
import jakarta.jws.WebParam;
import jakarta.jws.WebResult;
import jakarta.jws.WebService;
import jakarta.xml.ws.Service;
import jakarta.xml.ws.WebServiceException;
import javax.xml.namespace.QName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.Date;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import static org.junit.jupiter.api.Assertions.assertEquals;

@Tag("seeder")
public class MovieSeeder {

    private static final int MOVIES_COUNT = 250;

    private static final String MOVIE_SERVICE_URL = "https://localhost:8181/MovieService";
    private static final String MOVIES_CSV = "/movies.csv";

    private static final String DB_URL = "jdbc:postgresql://localhost:5432/movies";
    private static final String DB_USER = "movies";
    private static final String DB_PASSWORD = "movies";

    private static final String NAMESPACE = "urn:itmo:soa:movie:v1";

    @WebService(name = "MoviePortType", targetNamespace = NAMESPACE)
    public interface MoviePort {
        @WebResult(name = "movie")
        MovieResponse createMovie(@WebParam(name = "movie") CreateMovieRequest movie);
    }

    public static MoviePort client(String address) throws Exception {
        Service service = Service.create(URI.create(address + "?wsdl").toURL(), new QName(NAMESPACE, "MovieService"));
        return service.getPort(new QName(NAMESPACE, "MoviePort"), MoviePort.class);
    }

    private static final int MIN_COORDINATE = -1000;
    private static final int MAX_COORDINATE = 1000;
    private static final int MAX_OSCARS = 15;
    private static final double NO_PASSPORT_SHARE = 0.3;
    private static final double NO_HAIR_COLOR_SHARE = 0.25;

    private final Random random = new Random();

    @Test
    void seedMovies() throws Exception {
        List<CsvMovie> csv = readCsv();
        Collections.shuffle(csv, random);
        MoviePort client = client(MOVIE_SERVICE_URL);

        List<String> failures = new ArrayList<>();
        try (Connection db = DriverManager.getConnection(DB_URL, DB_USER, DB_PASSWORD);
             PreparedStatement setReleaseDate = db.prepareStatement("UPDATE movies SET creation_date = ? WHERE id = ?")) {
            for (int i = 0; i < MOVIES_COUNT; i++) {
                CsvMovie movie = csv.get(i % csv.size());
                MovieResponse created;
                try {
                    created = client.createMovie(toRequest(movie));
                } catch (WebServiceException e) {
                    failures.add(movie.title() + " → " + e.getMessage());
                    continue;
                }
                setReleaseDate.setDate(1, Date.valueOf(movie.releaseDate()));
                setReleaseDate.setInt(2, created.getId());
                setReleaseDate.executeUpdate();
            }
        }
        System.out.printf("Создано фильмов: %d из %d%n", MOVIES_COUNT - failures.size(), MOVIES_COUNT);
        assertEquals(List.of(), failures, "Не все фильмы созданы");
    }

    private CreateMovieRequest toRequest(CsvMovie movie) {
        String passportID = random.nextDouble() < NO_PASSPORT_SHARE ? null : passportID();
        String hairColor = random.nextDouble() < NO_HAIR_COLOR_SHARE ? null : any(Color.values()).name();
        PersonDto writer = new PersonDto(movie.screenwriter(), passportID, hairColor, any(Country.values()).name());
        CoordinatesDto coordinates = new CoordinatesDto(random.nextInt(MIN_COORDINATE, MAX_COORDINATE + 1),
                random.nextLong(MIN_COORDINATE, MAX_COORDINATE + 1));
        return new CreateMovieRequest(movie.title(), coordinates, random.nextInt(1, MAX_OSCARS + 1),
                movie.genre().name(), any(MpaaRating.values()).name(), writer);
    }

    private String passportID() {
        String alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";
        StringBuilder id = new StringBuilder();
        int length = random.nextInt(5, 11);
        for (int i = 0; i < length; i++) {
            id.append(alphabet.charAt(random.nextInt(alphabet.length())));
        }
        return id.toString();
    }

    private <T> T any(T[] values) {
        return values[random.nextInt(values.length)];
    }

    private static List<CsvMovie> readCsv() throws Exception {
        try (InputStream in = MovieSeeder.class.getResourceAsStream(MOVIES_CSV);
             BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            return reader.lines()
                    .skip(1)
                    .filter(line -> !line.isBlank())
                    .map(MovieSeeder::parseLine)
                    .map(f -> new CsvMovie(f.get(0), Integer.parseInt(f.get(1)), MovieGenre.valueOf(f.get(2)), f.get(3),
                            LocalDate.parse(f.get(4))))
                    .collect(ArrayList::new, ArrayList::add, ArrayList::addAll);
        }
    }

    private static List<String> parseLine(String line) {
        List<String> fields = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean quoted = false;
        for (char c : line.toCharArray()) {
            if (c == '"') {
                quoted = !quoted;
            } else if (c == ',' && !quoted) {
                fields.add(field.toString());
                field.setLength(0);
            } else {
                field.append(c);
            }
        }
        fields.add(field.toString());
        return fields;
    }

    private record CsvMovie(String title, int year, MovieGenre genre, String screenwriter, LocalDate releaseDate) {
    }
}
