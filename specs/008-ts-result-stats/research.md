# 설계 결정

1. **Decision**: RunStatistics 하나를 모든 Battle에 전달. **Rationale**: 누적과 순서를 유지하며 새 Run은 초기화된다. **Alternatives considered**: 종료 뒤 합산은 중복 합산 위험.
2. **Decision**: 카드 효과의 실제 EffectEntry를 처리 직후 집계. **Rationale**: 연타·막음·초과 회복이 실제량으로 정리된다. **Alternatives considered**: 클라이언트 로그 합산은 원칙 I 위반.
3. **Decision**: RUN_STATS 추가, VERSION=3. **Rationale**: 006과 같은 가산 확장. **Alternatives considered**: RUN_STATE 확장은 상태 크기·의미를 불필요하게 늘린다.
4. **Decision**: 피해/준 보호막/회복 부문, 동점 P1, 0 제외. **Rationale**: 단일 MVP보다 역할별 기여를 드러낸다.
5. **Decision**: 결과 기록 최근 3줄, 상태 글 한 줄씩. **Rationale**: 기존 그림·스크롤을 유지하면 통계 높이가 부족하다.

미결 사항 없음. 기존 코드·계약으로 결정했다. extensions.yml 없음.
