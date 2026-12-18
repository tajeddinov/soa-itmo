package com.itmo.soa.movie.api.soap.movie;

import com.itmo.soa.contract.request.movie.CoordinatesDto;
import com.itmo.soa.contract.request.movie.PersonDto;
import com.itmo.soa.contract.request.movie.UpdateMovieRequest;
import jakarta.xml.bind.annotation.XmlElement;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;

import java.util.Optional;

@Getter
@Setter
public class MoviePatch {
    private String name;
    private CoordinatesDto coordinates;
    private Integer oscarsCount;
    private String mpaaRating;
    private String genre;
    private PersonDto screenwriter;

    // JAXB calls these setters for xsi:nil, but skips them for omitted elements.
    @Getter(AccessLevel.NONE)
    @Setter(AccessLevel.NONE)
    private transient boolean genreSpecified;
    @Getter(AccessLevel.NONE)
    @Setter(AccessLevel.NONE)
    private transient boolean screenwriterSpecified;

    @XmlElement(nillable = true)
    public void setGenre(String genre) {
        this.genre = genre;
        genreSpecified = true;
    }

    @XmlElement(nillable = true)
    public void setScreenwriter(PersonDto screenwriter) {
        this.screenwriter = screenwriter;
        screenwriterSpecified = true;
    }

    UpdateMovieRequest toRequest() {
        return new UpdateMovieRequest(null, null, name, coordinates, oscarsCount,
                genreSpecified ? Optional.ofNullable(genre) : null, mpaaRating,
                screenwriterSpecified ? Optional.ofNullable(screenwriter) : null);
    }
}
