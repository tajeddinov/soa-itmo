package com.itmo.soa.movie.api.soap.movie;

import com.itmo.soa.contract.error.ErrorType;
import com.itmo.soa.contract.error.response.FieldError;
import jakarta.xml.ws.WebFault;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@WebFault(name = "MovieFault", targetNamespace = MovieEndpoint.NAMESPACE)
public class MovieFault extends Exception {
    private final Detail faultInfo;

    public MovieFault(String message, Detail faultInfo) {
        super(message);
        this.faultInfo = faultInfo;
    }

    public Detail getFaultInfo() {
        return faultInfo;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Detail {
        private ErrorType type;
        private List<FieldError> errors;
    }
}
