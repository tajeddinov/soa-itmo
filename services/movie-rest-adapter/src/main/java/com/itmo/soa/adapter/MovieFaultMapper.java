package com.itmo.soa.adapter;

import com.itmo.soa.adapter.soap.MovieFault;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;

import java.time.Instant;
import java.util.Map;

@Provider
public class MovieFaultMapper implements ExceptionMapper<MovieFault> {
    @Override
    public Response toResponse(MovieFault fault) {
        var detail = fault.getFaultInfo();
        int status = switch (detail.getType()) {
            case INVALID_DATA -> 400;
            case NOT_FOUND -> 404;
            case INVALID_OPERATION -> 409;
            case DOWNSTREAM_SERVICE_UNAVAILABLE -> 503;
        };
        return Response.status(status).type(MediaType.APPLICATION_JSON)
                .entity(Map.of("message", fault.getMessage(), "timestamp", Instant.now().toString(),
                        "errors", detail.getErrors())).build();
    }
}
