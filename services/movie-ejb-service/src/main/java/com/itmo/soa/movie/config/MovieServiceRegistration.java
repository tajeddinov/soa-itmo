package com.itmo.soa.movie.config;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.context.BeforeDestroyed;
import jakarta.enterprise.context.Initialized;
import jakarta.enterprise.event.Observes;
import org.kiwiproject.consul.Consul;
import org.kiwiproject.consul.ConsulException;
import org.kiwiproject.consul.model.agent.ImmutableRegistration;
import org.kiwiproject.consul.model.agent.Registration;
import org.kiwiproject.consul.option.ImmutableQueryParameterOptions;
import org.kiwiproject.consul.option.Options;

import java.net.URI;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

@ApplicationScoped
public class MovieServiceRegistration {

    private static final Logger LOG = Logger.getLogger(MovieServiceRegistration.class.getName());
    private static final String SERVICE_NAME = "movie-service";

    private Consul consul;
    private String serviceId;

    void register(@Observes @Initialized(ApplicationScoped.class) Object event) {
        String consulAddress = System.getProperty("CONSUL_HTTP_ADDR");
        if (consulAddress == null || consulAddress.isBlank()) {
            return;
        }

        URI movie = URI.create(System.getProperty("MOVIE_SERVICE_URL", ""));
        if (!"https".equalsIgnoreCase(movie.getScheme()) || movie.getHost() == null) {
            throw new IllegalStateException("MOVIE_SERVICE_URL must be an HTTPS URL");
        }

        int port = movie.getPort() == -1 ? 443 : movie.getPort();
        String serviceId = SERVICE_NAME + "-" + port;
        Registration registration = ImmutableRegistration.builder()
                .id(serviceId)
                .name(SERVICE_NAME)
                .address(movie.getHost())
                .port(port)
                .meta(Map.of("secure", "true"))
                .check(Registration.RegCheck.http(movie.resolve("/health/ready").toString(), 10, 3))
                .build();

        Consul client = Consul.builder()
                .withUrl(consulAddress)
                .withConnectTimeoutMillis(3000)
                .withReadTimeoutMillis(5000)
                .withPing(false)
                .build();
        try {
            client.agentClient().register(registration, Options.BLANK_QUERY_OPTIONS,
                    ImmutableQueryParameterOptions.builder().replaceExistingChecks(true).build());
            consul = client;
            this.serviceId = serviceId;
        } finally {
            if (consul == null) {
                client.destroy();
            }
        }
        LOG.log(Level.INFO, "Registered {0} in Consul", serviceId);
    }

    void deregister(@Observes @BeforeDestroyed(ApplicationScoped.class) Object event) {
        if (consul == null) {
            return;
        }

        try {
            consul.agentClient().deregister(serviceId);
        } catch (ConsulException e) {
            LOG.log(Level.WARNING, "Could not deregister Movie from Consul", e);
        } finally {
            consul.destroy();
        }
    }
}
