package com.itmo.soa.movie.infrastructure.storage.movie;

import com.itmo.soa.movie.domain.movie.model.MovieGenre;
import com.itmo.soa.movie.infrastructure.storage.movie.entity.MovieEntity;
import jakarta.data.repository.*;

import java.util.Optional;

@Repository(dataStore = "movies")
public interface JpaMovieRepository extends DataRepository<MovieEntity, Integer> {

    @Find
    Optional<MovieEntity> findById(@By(By.ID) Integer id);

    @Update
    MovieEntity update(MovieEntity entity);

    @Delete
    void delete(MovieEntity entity);

    @Delete
    int deleteByGenre(@By("genre") MovieGenre genre);
}
