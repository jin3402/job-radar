# job-radar

> 여러 채용·외주 플랫폼을 매일 대신 돌아보고, **내 이력에 맞는 공고만 점수와 근거를 붙여** 한 화면에 모아 주는 Spring Boot 서버

## 왜 만들었나
- 사람인·점핏·위시켓… 플랫폼마다 따로 들어가 보는 데 하루 1~2시간이 들었다. 정보가 많을수록 찾는 시간도 늘어난다.
- 그 시간을 회사별 자소서·면접 준비에 쓰려고, **수집·필터링·우선순위 매기기를 서버에 맡긴다.**
- 첫 회사에 들어간 뒤에도 "더 좋은 곳이 있었을까" 하는 아쉬움이 남지 않게, **경력 연차와 관심 회사 설정만 바꾸면 이직용으로 그대로 쓴다.**

## 구조
```mermaid
flowchart LR
  subgraph Server ["Spring Boot (상시 실행)"]
    SCH["CollectScheduler<br/>@Scheduled 매일 08:00 KST<br/>+ 재시작 시 보충 실행"] --> SVC
    API["POST /api/runs<br/>수동 실행"] --> SVC
    SVC[CollectService] --> S1[JumpitSource]
    SVC --> S2[WishketSource]
    SVC --> S3[SaraminApiSource]
    SVC --> M["Matcher<br/>0~100점 + 근거"]
    M --> DB[("PostgreSQL<br/>posting · collect_run<br/>Flyway")]
    SVC --> W[Discord/Slack 알림]
    DB --> REST["REST API<br/>/api/postings · /api/runs"]
    REST --> UI["대시보드<br/>(로그인 필요)"]
  end
```

| 패키지 | 역할 |
|---|---|
| `collect` | 사이트별 `Source` 구현, 예의 바른 `HttpFetcher`·`RobotsPolicy`, 파이프라인 `CollectService`, 스케줄러 |
| `match` | 규칙 기반 점수 계산 `Matcher`, 매칭 기준 `MatchingProfile` (application.yml에서 바인딩) |
| `persistence` | JPA 엔티티(`PostingEntity`, `CollectRunEntity`)와 리포지토리. 스키마는 Flyway로 관리 |
| `web` | REST API, 대시보드 조회 서비스 |
| `config` | 설정 바인딩, Spring Security(폼 로그인 + SPA용 CSRF), 실행기 |

### 설계 포인트
- **새 사이트 = `Source` 구현 하나.** `@Component`로 등록하면 `List<Source>`로 주입돼 파이프라인에 자동으로 붙는다.
- **실패 격리**: 사이트 하나가 막혀도 나머지는 계속 돌고, 실행 기록에 `PARTIAL`로 남는다. 소스 단위로 트랜잭션을 나눠 앞 소스 결과는 저장된다.
- **중복 실행 방지**: 수집은 전용 스레드 하나에서만 돈다. 스케줄과 수동 실행이 겹치면 뒤엣것은 409로 거절.
- **놓친 날 보충**: 08:00에 서버가 꺼져 있었으면, 다음 시작 때 "오늘 성공한 실행이 없으면" 한 번 수집한다.
- **중복 제거와 내 상태 보존**: `(source, external_id)` 유니크. 다시 수집돼도 내용·점수만 갱신하고, 처음 본 날과 내가 누른 관심·지원함·숨김은 유지한다.
- **예의 바른 크롤링**: `robots.txt`를 직접 해석해 막힌 경로는 요청하지 않고, `Crawl-delay`를 지키며(위시켓 5초), 429·5xx만 지수 백오프로 재시도한다. 403·CAPTCHA 같은 봇 차단은 **우회하지 않는다.**
- **비공개**: 대시보드·API는 로그인 뒤에만 보인다. 회사별 점수가 외부에 노출되지 않는다.

### 매칭 규칙 (`Matcher`)
| 항목 | 점수 | 기준 |
|---|---:|---|
| 기술 일치 | 50 | 공고 기술 중 내 기술의 숙련도 가중합. "Java"가 "JavaScript"에 걸리지 않게 경계 확인 |
| 직무 일치 | 25 | 제목·직무명에 원하는 직무 키워드 |
| 경력 적합 | 25 | 신입 가능이거나 요구 경력 ≤ 상한이면 만점, 1~2년 초과면 10점 |
| 관심 회사 | +15 | 앞부분 일치("토스씨엑스" O, "26도라인"은 "라인" X) |

70점 이상은 **APPLY**, 45점 이상은 **REVIEW**, 나머지는 SKIP.
- 겹치는 기술이 없거나, 마감됐거나, 요구 경력이 상한+2년을 넘으면 SKIP.
- 경력이 모자란 공고는 점수가 높아도 REVIEW까지만 올린다.

## 수집 소스 현황
사이트 20여 곳과 공식 API 조사 결과(robots.txt, API 제공 범위·호출 제한·요금·상업적 이용 조건, 관련 판례)는 [docs/SOURCES.md](docs/SOURCES.md)에 있다.

| 구분 | 사이트 |
|---|---|
| 소스 | 방식 | 비고 |
|---|---|---|
| 점핏 | 웹이 쓰는 공개 JSON | 기술 스택까지 옴 |
| 위시켓 | 프로젝트 sitemap + 상세 JSON-LD | `Crawl-delay: 5` |
| 잡다 | sitemap + 상세 `__NEXT_DATA__` | 기술 정보 없음 → REVIEW까지만 |
| 캐치 | 목록 페이지 + 상세 JSON-LD | 3초 간격 (1.5초에서 429) |
| 이랜서 | sitemap + 상세 JSON-LD | 프리랜서, 제목에서 등급·기간 추출 |
| 링커리어 | sitemap + Apollo 캐시 | 인턴·교육·일경험만. 담당자 연락처는 읽지 않음 |
| 잡코리아 | 직무별 목록 1페이지 | 상세는 안 읽음 (판례 당사자라 최소한만) |
| 사람인 | 공식 API (일 500건) | `SARAMIN_ACCESS_KEY` 넣으면 켜짐 |
| 워크넷 | 공공데이터포털 API (비상업) | `WORKNET_API_KEY` 넣으면 켜짐 |

⛔ 수집하지 않는 곳 (차단을 우회하지 않음): 원티드, 인크루트, 피플앤잡, 프로그래머스, 리멤버, 슈퍼루키, 자소설닷컴, 링크드인, 크몽, 원티드 긱스, 숨고, 잡플래닛·로켓펀치(실제 페이지 403), 프리모아(목록이 JS 렌더링, 상세는 robots 금지).

## 지원 단계는 "반자동"
- 점수가 높은 공고는 알림과 대시보드로 올라온다.
- 공고마다 **간편 지원 / 홈페이지 지원** 배지가 붙는다. 간편 지원끼리 모아 한 번에 처리한다.
- **관심 공고 복사** 버튼으로 지원할 공고 목록을 Markdown으로 뽑아 Claude 세션에 넘기면, 브라우저에서 지원서를 채우고 제출 직전에 멈춘다. 흐름과 비용 줄이는 법은 [docs/APPLY.md](docs/APPLY.md).
- `JOBRADAR_INBOX_DIR`을 지정하면, APPLY 공고가 취준 워크스페이스의 `02_jd/inbox/` 형식으로도 떨어져 자소서 작성 흐름으로 이어진다.
- **최종 제출은 사람이 한다.** 플랫폼 약관 대부분이 자동 지원·자동 로그인을 금지하고, 공고마다 자소서 문항이 달라서다.

## 실행
```bash
./gradlew test       # 단위 + 통합 테스트 28개 (H2)
./gradlew bootRun    # http://localhost:8080 (로컬은 파일 H2: ./data)
```
`JOBRADAR_ADMIN_PASSWORD`를 넣지 않으면 시작 로그에 임시 비밀번호가 한 번 찍힌다 (아이디 `admin`).

| 환경변수 | 용도 |
|---|---|
| `JOBRADAR_ADMIN_PASSWORD` | 대시보드 로그인 비밀번호 |
| `SARAMIN_ACCESS_KEY` | 사람인 Open API 키 |
| `WORKNET_API_KEY` | 공공데이터포털 워크넷 채용정보 인증키 |
| `JOBRADAR_WEBHOOK_URL` | Discord/Slack Incoming Webhook (선택) |
| `JOBRADAR_DASHBOARD_URL` | 알림에 붙일 대시보드 주소 (선택) |
| `JOBRADAR_INBOX_DIR` | APPLY 공고를 내보낼 폴더 (선택, 로컬용) |
| `SPRING_PROFILES_ACTIVE=prod` + `DATABASE_URL`·`DATABASE_USERNAME`·`DATABASE_PASSWORD` | 운영 PostgreSQL |

매칭 기준(기술 가중치·직무 키워드·관심 회사·경력 상한)의 예시값은 `src/main/resources/application.yml`의 `jobradar.profile`에 있다. 내 실제 기준은 `config/profile.example.yml`을 `config/profile.yml`로 복사해 고친다 (git에 올라가지 않음, compose가 컨테이너에 읽기 전용으로 붙임).

## 배포
AWS Lightsail 단계별 안내는 [docs/DEPLOY.md](docs/DEPLOY.md) (생성 시 붙여 넣는 [launch script](deploy/lightsail-launch.sh) 포함).

서버 한 대 + Docker Compose (앱 + PostgreSQL):
```bash
cp .env.example .env   # 비밀번호·키 채우기
cp config/profile.example.yml config/profile.yml   # 내 매칭 기준
docker compose up -d --build
```
- 앱 포트는 `127.0.0.1:8080`에만 열린다. 외부 접속은 앞단 리버스 프록시(Caddy 등, HTTPS)로 연다.
- 상시 실행이 필요하다: 스케줄러가 서버 안에서 돈다. 메모리 1GB 정도면 충분하다.
- 비밀값은 `.env`에만 두고 저장소에 올리지 않는다 (`.gitignore` 처리됨).
- GitHub Actions(`ci.yml`)는 push마다 테스트와 Docker 이미지 빌드를 검증한다.

## 로드맵
- [x] 잡다·캐치·이랜서·링커리어·잡코리아·워크넷 소스 추가
- [x] 간편 지원 / 홈페이지 지원 구분
- [ ] 공고 상세 본문까지 읽어 자격요건·우대사항 매칭
- [ ] LLM으로 공고 요약 + 포폴 앵글 추천 (규칙 점수는 유지하고 보조 신호로)
- [ ] 실제 지원·서류합격 결과로 매칭 가중치 보정
- [ ] 운영 지표: 소스별 성공률·수집량을 Actuator/Micrometer로 노출
