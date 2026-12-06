package io.github.jin3402.jobradar.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;

public interface CollectRunRepository extends JpaRepository<CollectRunEntity, Long> {

    List<CollectRunEntity> findTop20ByOrderByStartedAtDesc();

    boolean existsByStartedAtAfterAndStatusNot(Instant after, CollectRunEntity.Status status);
}
