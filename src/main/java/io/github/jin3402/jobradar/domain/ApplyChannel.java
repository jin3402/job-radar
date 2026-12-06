package io.github.jin3402.jobradar.domain;

/**
 * 어디서 지원하는지. 대시보드에서 "간편 지원"끼리 모아 한 번에 처리할 수 있게 한다.
 * 사이트가 공고마다 알려 주면(잡코리아 즉시지원/홈페이지 지원) 그 값을, 아니면 소스 기본값을 쓴다.
 */
public enum ApplyChannel {
    /** 플랫폼 안에서 저장된 이력서로 지원 (점핏·잡다·잡코리아 즉시지원·위시켓·이랜서) */
    PLATFORM("간편 지원"),
    /** 회사 채용 홈페이지로 이동해서 지원 */
    HOMEPAGE("홈페이지 지원"),
    /** 공고를 열어 봐야 안다 */
    UNKNOWN("지원 방법 확인");

    private final String label;

    ApplyChannel(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    /** 공고별 정보가 없을 때 쓰는 소스 기본값. 확실히 플랫폼 지원인 곳만 PLATFORM으로 둔다. */
    public static ApplyChannel defaultFor(String source) {
        if (source == null) return UNKNOWN;
        return switch (source) {
            case "jumpit", "jobda", "wishket", "elancer" -> PLATFORM;
            default -> UNKNOWN;
        };
    }
}
