package com.itmo.soa.oscar.config;

import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.consul.discovery.ConsulDiscoveryClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.http.client.support.HttpRequestWrapper;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.net.http.HttpClient;
import java.util.List;

@Configuration
public class MovieServiceIntegrationConfig {

    private static final String MOVIE_SERVICE = "movie-service";

    @Bean
    public RestClient movieServiceRestClient(MovieServiceProperties properties,
                                             ConsulDiscoveryClient consul) {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(properties.connectTimeout())
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(properties.readTimeout());

        return RestClient.builder()
                .requestFactory(requestFactory)
                .requestInterceptor((request, body, execution) -> {
                    ServiceInstance movie = findMovieInstance(consul);
                    URI uri = UriComponentsBuilder.fromUri(request.getURI())
                            .scheme("https")
                            .host(movie.getHost())
                            .port(movie.getPort())
                            .build(true)
                            .toUri();
                    HttpRequest resolved = new HttpRequestWrapper(request) {
                        @Override
                        public URI getURI() {
                            return uri;
                        }
                    };
                    return execution.execute(resolved, body);
                })
                .build();
    }

    private static ServiceInstance findMovieInstance(ConsulDiscoveryClient consul) {
        List<ServiceInstance> instances;
        try {
            instances = consul.getInstances(MOVIE_SERVICE);
        } catch (RestClientException | IllegalStateException e) {
            throw new RestClientException("Не удалось получить адрес Movie Service из Consul", e);
        }
        return instances.stream()
                .filter(ServiceInstance::isSecure)
                .findFirst()
                .orElseThrow(() -> new RestClientException("В Consul нет доступного HTTPS-экземпляра Movie Service"));
    }
}
