package io.github.jin3402.jobradar.domain;

/** 내가 대시보드에서 표시한 상태. 수집이 다시 돌아도 덮어쓰지 않는다. */
public enum UserStatus {
    NONE,
    INTERESTED,
    APPLIED,
    HIDDEN
}
