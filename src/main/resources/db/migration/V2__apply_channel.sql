-- 지원 방법 (PLATFORM 간편 지원 / HOMEPAGE 홈페이지 지원 / UNKNOWN). 기존 행은 null → 앱에서 소스 기본값으로 읽는다.
ALTER TABLE posting ADD COLUMN apply_channel VARCHAR(20);
