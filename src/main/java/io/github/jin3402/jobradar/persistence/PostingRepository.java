package io.github.jin3402.jobradar.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface PostingRepository extends JpaRepository<PostingEntity, Long> {

    Optional<PostingEntity> findBySourceAndExternalId(String source, String externalId);

    /** 진행 중인 공고: 마감 전이고 최근 n일 안에 다시 확인된 것. */
    @Query("""
            select p from PostingEntity p
            where (p.deadline is null or p.deadline >= :today) and p.lastSeen >= :seenSince
            order by p.score desc, p.firstSeen desc""")
    List<PostingEntity> findActive(@Param("today") LocalDate today, @Param("seenSince") LocalDate seenSince);
}
