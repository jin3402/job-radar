package io.github.jin3402.jobradar.domain;

/** 매칭 결과에 따른 다음 행동. */
public enum Decision {
    /** 지원 권장: 자소서 초안 큐(02_jd/inbox)로 보낸다. */
    APPLY,
    /** 애매함: 리포트에만 올리고 사람이 판단한다. */
    REVIEW,
    /** 맞지 않음: 저장만 하고 알리지 않는다. */
    SKIP
}
