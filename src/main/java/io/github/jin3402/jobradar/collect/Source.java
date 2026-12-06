package io.github.jin3402.jobradar.collect;

import io.github.jin3402.jobradar.domain.Posting;

import java.time.LocalDate;
import java.util.List;

/**
 * 공고 수집 소스 1개 (사이트 1개). 새 사이트는 이 인터페이스만 구현하면 파이프라인에 붙는다.
 */
public interface Source {

    /** 소스 id. DB·리포트·CLI(--sources)에서 쓴다. */
    String id();

    /** API 키가 없는 등 지금 돌릴 수 없으면 false. 파이프라인은 건너뛰고 로그만 남긴다. */
    default boolean isEnabled() {
        return true;
    }

    /** since 이후 올라온(또는 갱신된) 공고를 최대 limit개 가져온다. */
    List<Posting> fetch(LocalDate since, int limit) throws Exception;
}
