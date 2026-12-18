package com.itmo.soa.movie.api.soap.movie;

import com.itmo.soa.contract.request.movie.CreateMovieRequest;
import com.itmo.soa.movie.domain.movie.service.MovieService;
import com.itmo.soa.movie.domain.movie.service.filters.SearchDictionaryFilter;
import com.sun.net.httpserver.HttpServer;
import com.itmo.soa.movie.seeder.MovieSeeder;
import jakarta.validation.Validation;
import jakarta.xml.bind.JAXBContext;
import jakarta.xml.ws.soap.SOAPFaultException;
import jakarta.xml.ws.Endpoint;
import org.junit.jupiter.api.Test;

import javax.xml.transform.stream.StreamSource;
import java.io.StringReader;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class MovieEndpointTest {

    @Test
    void publishesWsdlAndHandlesSoapRequests() throws Exception {
        MovieEndpoint service = new MovieEndpoint();
        service.movieService = new MovieService() {
            @Override
            public SearchDictionaryFilter searchDictionary() {
                return new SearchDictionaryFilter();
            }
        };
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        Endpoint endpoint = Endpoint.create(service);
        try {
            endpoint.publish(server.createContext("/MovieService"));
            server.start();
            URI uri = URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/MovieService");
            try (HttpClient client = HttpClient.newHttpClient();
                 var factory = Validation.buildDefaultValidatorFactory()) {
                service.validator = factory.getValidator();
                var wsdl = client.send(HttpRequest.newBuilder(URI.create(uri + "?wsdl")).build(),
                        HttpResponse.BodyHandlers.ofString());
                assertEquals(200, wsdl.statusCode());
                for (String operation : new String[]{"getMovies", "getMovieById", "createMovie", "updateMovie",
                        "deleteMovie", "deleteMoviesByGenre", "getGenres", "getCountries", "getColors", "getMpaaRatings"}) {
                    assertTrue(wsdl.body().contains("name=\"" + operation + "\""), operation);
                }
                var genres = send(client, uri, "<m:getGenres><search>dram</search></m:getGenres>");
                assertEquals(200, genres.statusCode(), genres.body());
                assertTrue(genres.body().contains(">DRAMA<"));
                assertFalse(genres.body().contains(">ACTION<"));

                var fault = send(client, uri, "<m:getMovieById><id>0</id></m:getMovieById>");
                assertEquals(500, fault.statusCode(), fault.body());
                assertTrue(fault.body().contains("MovieFault"), fault.body());
                assertTrue(fault.body().contains("INVALID_DATA"));
                var port = MovieSeeder.client(uri.toString());
                var error = assertThrows(SOAPFaultException.class, () -> port.createMovie(
                        new CreateMovieRequest()));
                assertTrue(error.getFault().getDetail().getTextContent().contains("INVALID_DATA"));
            }
        } finally {
            endpoint.stop();
            server.stop(0);
        }
    }

    private HttpResponse<String> send(HttpClient client, URI uri, String body) throws Exception {
        String envelope = """
                <s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" xmlns:m="urn:itmo:soa:movie:v1">
                    <s:Body>%s</s:Body>
                </s:Envelope>
                """.formatted(body);
        return client.send(HttpRequest.newBuilder(uri)
                .header("Content-Type", "text/xml; charset=utf-8")
                .POST(HttpRequest.BodyPublishers.ofString(envelope)).build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void distinguishesNilFromOmittedPatchFields() throws Exception {
        String xml = """
                <patch xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance">
                    <genre xsi:nil="true"/>
                    <oscarsCount>3</oscarsCount>
                </patch>
                """;
        var unmarshaller = JAXBContext.newInstance(MoviePatch.class).createUnmarshaller();
        var patch = unmarshaller.unmarshal(new StreamSource(new StringReader(xml)), MoviePatch.class)
                .getValue().toRequest();
        assertEquals(Optional.empty(), patch.getGenre());
        assertNull(patch.getScreenwriter());
        assertEquals(3, patch.getOscarsCount());
    }
}
